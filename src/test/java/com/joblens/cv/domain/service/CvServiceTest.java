package com.joblens.cv.domain.service;

import com.joblens.cv.domain.exception.FileStorageException;
import com.joblens.cv.domain.repository.CvRepository;
import com.joblens.cv.domain.storage.FileStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CvServiceTest {

    private static final long USER_ID = 42L;

    @Mock
    private FileStorage fileStorage;

    @Mock
    private CvRepository cvRepository;

    @InjectMocks
    private CvService cvService;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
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
        doThrow(new FileStorageException("Could not delete file")).when(fileStorage).delete("broken.pdf");

        cvService.deleteAllForUser(USER_ID);

        assertThatCode(this::commit).doesNotThrowAnyException();
        verify(cvRepository).deleteAllByUserId(USER_ID);
        verify(fileStorage).delete("first.pdf");
        verify(fileStorage).delete("broken.pdf");
        verify(fileStorage).delete("third.pdf");
    }

    private void commit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
    }
}
