package com.joblens.cv.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.cv.api.CvReference;
import com.joblens.cv.domain.entity.Cv;
import com.joblens.cv.domain.exception.CvFileEmptyException;
import com.joblens.cv.domain.exception.CvFileWithoutTextException;
import com.joblens.cv.domain.exception.CvLimitExceededException;
import com.joblens.cv.domain.exception.CvNotFoundException;
import com.joblens.cv.domain.exception.CvReadException;
import com.joblens.cv.domain.exception.FileStorageException;
import com.joblens.cv.domain.repository.CvRepository;
import com.joblens.cv.domain.storage.FileStorage;
import com.joblens.cv.infrastructure.CvProperties;
import com.joblens.cv.web.dto.response.CvResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CvServiceTest {

    private static final long USER_ID = 42L;
    private static final int MAX_PER_USER = 3;
    private static final AuthenticatedUser AUTHENTICATED_USER = new AuthenticatedUser(USER_ID, UUID.randomUUID());
    private static final String FILE_NAME = "cv.pdf";
    private static final byte[] BYTES = "%PDF-1.7 content".getBytes(StandardCharsets.US_ASCII);
    private static final String TEXT = "Jane Doe";
    private static final String STORAGE_KEY_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.pdf";

    @Mock
    private CvFileValidator cvFileValidator;

    @Mock
    private PdfTextExtractor pdfTextExtractor;

    @Mock
    private FileStorage fileStorage;

    @Mock
    private CvRepository cvRepository;

    private CvService cvService;

    private final MultipartFile file = new MockMultipartFile("file", FILE_NAME, "application/pdf", BYTES);

    @BeforeEach
    void setUp() {
        cvService = new CvService(cvFileValidator, pdfTextExtractor, fileStorage, cvRepository,
                new CvProperties(DataSize.ofMegabytes(1), 2, 20_000, MAX_PER_USER));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    // upload

    @Test
    void upload_oneCvBelowLimit_savesCvAndReturnsResponse() {
        givenValidUpload();
        when(cvRepository.save(any(Cv.class))).thenAnswer(returnsFirstArg());

        CvResponse response = cvService.upload(AUTHENTICATED_USER, file);

        Cv saved = captureSavedCv();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getFileName()).isEqualTo(FILE_NAME);
        assertThat(saved.getContent()).isEqualTo(TEXT);
        assertThat(saved.getStorageKey()).matches(STORAGE_KEY_PATTERN);
        assertThat(response.publicId()).isEqualTo(saved.getPublicId());
        assertThat(response.fileName()).isEqualTo(FILE_NAME);
    }

    @Test
    void upload_validPdf_storesUploadedBytesUnderSavedStorageKey() throws IOException {
        givenValidUpload();
        when(cvRepository.save(any(Cv.class))).thenAnswer(returnsFirstArg());

        cvService.upload(AUTHENTICATED_USER, file);

        ArgumentCaptor<InputStream> content = ArgumentCaptor.forClass(InputStream.class);
        verify(fileStorage).store(anyString(), content.capture());
        assertThat(content.getValue().readAllBytes()).isEqualTo(BYTES);
        String savedKey = captureSavedCv().getStorageKey();
        verify(fileStorage).store(savedKey, content.getValue());
    }

    @Test
    void upload_validPdf_validatesCountsExtractsStoresAndSavesInOrder() {
        givenValidUpload();
        when(cvRepository.save(any(Cv.class))).thenAnswer(returnsFirstArg());

        cvService.upload(AUTHENTICATED_USER, file);

        InOrder inOrder = inOrder(cvFileValidator, cvRepository, pdfTextExtractor, fileStorage);
        inOrder.verify(cvFileValidator).validate(FILE_NAME, BYTES);
        inOrder.verify(cvRepository).countByUserId(USER_ID);
        inOrder.verify(pdfTextExtractor).extract(BYTES);
        inOrder.verify(fileStorage).store(anyString(), any(InputStream.class));
        inOrder.verify(cvRepository).save(any(Cv.class));
    }

    @Test
    void upload_unreadableFile_throwsCvReadExceptionWithoutTouchingDependencies() throws IOException {
        MultipartFile unreadableFile = mock(MultipartFile.class);
        IOException cause = new IOException("stream closed");
        when(unreadableFile.getBytes()).thenThrow(cause);

        assertThatThrownBy(() -> cvService.upload(AUTHENTICATED_USER, unreadableFile))
                .isInstanceOf(CvReadException.class)
                .hasCause(cause);
        verifyNoInteractions(cvFileValidator, cvRepository, pdfTextExtractor, fileStorage);
    }

    @Test
    void upload_invalidFile_propagatesWithoutCountingOrStoring() {
        doThrow(new CvFileEmptyException()).when(cvFileValidator).validate(FILE_NAME, BYTES);

        assertThatThrownBy(() -> cvService.upload(AUTHENTICATED_USER, file))
                .isInstanceOf(CvFileEmptyException.class);
        verifyNoInteractions(cvRepository, pdfTextExtractor, fileStorage);
    }

    @Test
    void upload_cvLimitReached_throwsCvLimitExceededException() {
        when(cvRepository.countByUserId(USER_ID)).thenReturn((long) MAX_PER_USER);

        assertThatThrownBy(() -> cvService.upload(AUTHENTICATED_USER, file))
                .isInstanceOf(CvLimitExceededException.class);
        verifyNoInteractions(pdfTextExtractor, fileStorage);
        verify(cvRepository, never()).save(any(Cv.class));
    }

    @Test
    void upload_extractionFails_propagatesWithoutStoringOrSaving() {
        when(cvRepository.countByUserId(USER_ID)).thenReturn(0L);
        when(pdfTextExtractor.extract(BYTES)).thenThrow(new CvFileWithoutTextException());

        assertThatThrownBy(() -> cvService.upload(AUTHENTICATED_USER, file))
                .isInstanceOf(CvFileWithoutTextException.class);
        verifyNoInteractions(fileStorage);
        verify(cvRepository, never()).save(any(Cv.class));
    }

    @Test
    void upload_storageFails_propagatesWithoutSavingOrDeleting() {
        givenValidUpload();
        doThrow(new FileStorageException("Could not store file"))
                .when(fileStorage).store(anyString(), any(InputStream.class));

        assertThatThrownBy(() -> cvService.upload(AUTHENTICATED_USER, file))
                .isInstanceOf(FileStorageException.class)
                .hasMessage("Could not store file");
        verify(cvRepository, never()).save(any(Cv.class));
        verify(fileStorage, never()).delete(anyString());
    }

    @Test
    void upload_saveFails_deletesStoredFileAndRethrowsSaveException() {
        givenValidUpload();
        RuntimeException saveException = new RuntimeException("save failed");
        when(cvRepository.save(any(Cv.class))).thenThrow(saveException);

        assertThatThrownBy(() -> cvService.upload(AUTHENTICATED_USER, file)).isSameAs(saveException);
        String storedKey = captureStoredKey();
        verify(fileStorage).delete(storedKey);
    }

    @Test
    void upload_saveAndCleanupFail_rethrowsSaveException() {
        givenValidUpload();
        RuntimeException saveException = new RuntimeException("save failed");
        when(cvRepository.save(any(Cv.class))).thenThrow(saveException);
        doThrow(new FileStorageException("Could not delete file")).when(fileStorage).delete(anyString());

        assertThatThrownBy(() -> cvService.upload(AUTHENTICATED_USER, file)).isSameAs(saveException);
        String storedKey = captureStoredKey();
        verify(fileStorage).delete(storedKey);
    }

    // list

    @Test
    void list_severalCvs_returnsResponsesInRepositoryOrder() {
        Cv newest = new Cv(USER_ID, "newest.pdf", TEXT, "newest-key.pdf");
        Cv oldest = new Cv(USER_ID, "oldest.pdf", TEXT, "oldest-key.pdf");
        when(cvRepository.findByUserIdOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of(newest, oldest));

        List<CvResponse> responses = cvService.list(AUTHENTICATED_USER);

        assertThat(responses).extracting(CvResponse::publicId)
                .containsExactly(newest.getPublicId(), oldest.getPublicId());
        assertThat(responses).extracting(CvResponse::fileName)
                .containsExactly("newest.pdf", "oldest.pdf");
    }

    @Test
    void list_noCvs_returnsEmptyList() {
        when(cvRepository.findByUserIdOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of());

        assertThat(cvService.list(AUTHENTICATED_USER)).isEmpty();
    }

    // getFile

    @Test
    void getFile_ownCv_returnsFileNameAndStoredContent() {
        Cv cv = new Cv(USER_ID, FILE_NAME, TEXT, "stored-key.pdf");
        InputStream content = new ByteArrayInputStream(BYTES);
        when(cvRepository.findByPublicIdAndUserId(cv.getPublicId(), USER_ID)).thenReturn(Optional.of(cv));
        when(fileStorage.load("stored-key.pdf")).thenReturn(content);

        CvFile cvFile = cvService.getFile(AUTHENTICATED_USER, cv.getPublicId());

        assertThat(cvFile.fileName()).isEqualTo(FILE_NAME);
        assertThat(cvFile.content()).isSameAs(content);
    }

    // Also covers another user's CV: the lookup is scoped to the authenticated user's id.
    @Test
    void getFile_cvNotFoundForUser_throwsCvNotFoundExceptionWithoutLoading() {
        UUID publicId = UUID.randomUUID();
        when(cvRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cvService.getFile(AUTHENTICATED_USER, publicId))
                .isInstanceOf(CvNotFoundException.class);
        verifyNoInteractions(fileStorage);
    }

    @Test
    void getFile_storageLoadFails_propagates() {
        Cv cv = new Cv(USER_ID, FILE_NAME, TEXT, "stored-key.pdf");
        when(cvRepository.findByPublicIdAndUserId(cv.getPublicId(), USER_ID)).thenReturn(Optional.of(cv));
        when(fileStorage.load("stored-key.pdf")).thenThrow(new FileStorageException("File not found"));

        assertThatThrownBy(() -> cvService.getFile(AUTHENTICATED_USER, cv.getPublicId()))
                .isInstanceOf(FileStorageException.class)
                .hasMessage("File not found");
    }

    // findOwnedCvIdByUser

    @Test
    void findOwnedCvIdByUser_ownCv_returnsInternalId() {
        UUID publicId = UUID.randomUUID();
        when(cvRepository.findIdByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.of(7L));

        Optional<Long> cvId = cvService.findOwnedCvIdByUser(publicId, USER_ID);

        assertThat(cvId).contains(7L);
    }

    // Also covers another user's CV: the lookup is scoped to the given user's id.
    @Test
    void findOwnedCvIdByUser_cvNotFoundForUser_returnsEmpty() {
        UUID publicId = UUID.randomUUID();
        when(cvRepository.findIdByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThat(cvService.findOwnedCvIdByUser(publicId, USER_ID)).isEmpty();
    }

    // findPublicIdById

    @Test
    void findPublicIdById_existingCv_returnsPublicId() {
        UUID publicId = UUID.randomUUID();
        when(cvRepository.findPublicIdById(7L)).thenReturn(Optional.of(publicId));

        assertThat(cvService.findPublicIdById(7L)).contains(publicId);
    }

    @Test
    void findPublicIdById_cvNotFound_returnsEmpty() {
        when(cvRepository.findPublicIdById(7L)).thenReturn(Optional.empty());

        assertThat(cvService.findPublicIdById(7L)).isEmpty();
    }

    // findOwnedCvContentByUser

    @Test
    void findOwnedCvContentByUser_ownCv_returnsStoredContent() {
        when(cvRepository.findContentByIdAndUserId(7L, USER_ID)).thenReturn(Optional.of("Jane Doe, Java developer"));

        assertThat(cvService.findOwnedCvContentByUser(7L, USER_ID)).contains("Jane Doe, Java developer");
        verifyNoInteractions(fileStorage);
    }

    // Also covers another user's CV: the lookup is scoped to the given user's id.
    @Test
    void findOwnedCvContentByUser_cvNotFoundForUser_returnsEmpty() {
        when(cvRepository.findContentByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

        assertThat(cvService.findOwnedCvContentByUser(7L, USER_ID)).isEmpty();
    }

    // findReferencesByIds

    @Test
    void findReferencesByIds_existingCvs_returnsReferencesKeyedById() {
        CvReference first = new CvReference(7L, UUID.randomUUID(), "cv-java.pdf");
        CvReference second = new CvReference(8L, UUID.randomUUID(), "cv-kotlin.pdf");
        when(cvRepository.findReferencesByIds(List.of(7L, 8L))).thenReturn(List.of(first, second));

        assertThat(cvService.findReferencesByIds(List.of(7L, 8L)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(7L, first, 8L, second));
    }

    @Test
    void findReferencesByIds_emptyCollection_returnsEmptyMapWithoutQuerying() {
        assertThat(cvService.findReferencesByIds(List.of())).isEmpty();

        verifyNoInteractions(cvRepository);
    }

    // deleteAllForUser

    @Test
    void deleteAllForUser_severalCvs_deletesRowsAndFilesAfterCommit() {
        when(cvRepository.findStorageKeysByUserId(USER_ID))
                .thenReturn(List.of("first.pdf", "second.pdf", "third.pdf"));

        cvService.deleteAllForUser(USER_ID);

        verify(cvRepository).deleteAllByUserId(USER_ID);
        verify(fileStorage, never()).delete(anyString());

        commit();

        verify(fileStorage).delete("first.pdf");
        verify(fileStorage).delete("second.pdf");
        verify(fileStorage).delete("third.pdf");
    }

    @Test
    void deleteAllForUser_transactionNotCommitted_keepsFiles() {
        when(cvRepository.findStorageKeysByUserId(USER_ID)).thenReturn(List.of("first.pdf"));

        cvService.deleteAllForUser(USER_ID);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(fileStorage, never()).delete(anyString());
    }

    @Test
    void deleteAllForUser_noCvs_deletesNothing() {
        when(cvRepository.findStorageKeysByUserId(USER_ID)).thenReturn(List.of());

        cvService.deleteAllForUser(USER_ID);
        commit();

        verify(cvRepository, never()).deleteAllByUserId(anyLong());
        verify(fileStorage, never()).delete(anyString());
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }

    @Test
    void deleteAllForUser_storageFailureOnOneFile_deletesRemainingFilesWithoutThrowing() {
        when(cvRepository.findStorageKeysByUserId(USER_ID))
                .thenReturn(List.of("first.pdf", "broken.pdf", "third.pdf"));
        doNothing().when(fileStorage).delete("first.pdf");
        doThrow(new FileStorageException("Could not delete file")).when(fileStorage).delete("broken.pdf");
        doNothing().when(fileStorage).delete("third.pdf");

        cvService.deleteAllForUser(USER_ID);

        assertThatCode(this::commit).doesNotThrowAnyException();
        verify(cvRepository).deleteAllByUserId(USER_ID);
        verify(fileStorage).delete("first.pdf");
        verify(fileStorage).delete("broken.pdf");
        verify(fileStorage).delete("third.pdf");
    }

    // One CV below the limit, so the limit check passes at its boundary.
    private void givenValidUpload() {
        when(cvRepository.countByUserId(USER_ID)).thenReturn((long) MAX_PER_USER - 1);
        when(pdfTextExtractor.extract(BYTES)).thenReturn(TEXT);
    }

    private Cv captureSavedCv() {
        ArgumentCaptor<Cv> captor = ArgumentCaptor.forClass(Cv.class);
        verify(cvRepository).save(captor.capture());
        return captor.getValue();
    }

    private String captureStoredKey() {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(fileStorage).store(captor.capture(), any(InputStream.class));
        return captor.getValue();
    }

    private void commit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
    }
}
