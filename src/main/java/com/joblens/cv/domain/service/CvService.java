package com.joblens.cv.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.cv.api.CvApi;
import com.joblens.cv.api.CvReference;
import com.joblens.cv.domain.entity.Cv;
import com.joblens.cv.domain.exception.CvLimitExceededException;
import com.joblens.cv.domain.exception.CvNotFoundException;
import com.joblens.cv.domain.exception.CvReadException;
import com.joblens.cv.domain.repository.CvRepository;
import com.joblens.cv.domain.storage.FileStorage;
import com.joblens.cv.infrastructure.CvProperties;
import com.joblens.cv.web.dto.response.CvResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CvService implements CvApi {

    private final CvFileValidator cvFileValidator;
    private final PdfTextExtractor pdfTextExtractor;
    private final FileStorage fileStorage;
    private final CvRepository cvRepository;
    private final CvProperties cvProperties;

    public CvResponse upload(AuthenticatedUser authenticatedUser, MultipartFile file) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new CvReadException("Could not read uploaded file", e);
        }

        cvFileValidator.validate(file.getOriginalFilename(), bytes);

        Long userId = authenticatedUser.id();
        if (cvRepository.countByUserId(userId) >= cvProperties.maxPerUser()) {
            throw new CvLimitExceededException();
        }

        String content = pdfTextExtractor.extract(bytes);
        String storageKey = UUID.randomUUID() + ".pdf";
        fileStorage.store(storageKey, new ByteArrayInputStream(bytes));

        Cv savedCv;
        try {
            savedCv = cvRepository.save(new Cv(userId, file.getOriginalFilename(), content, storageKey));
        } catch (RuntimeException e) {
            try {
                fileStorage.delete(storageKey);
            } catch (RuntimeException deleteException) {
                log.warn("Could not delete stored file {} after failed save", storageKey, deleteException);
            }
            throw e;
        }
        return toResponse(savedCv);
    }

    public List<CvResponse> list(AuthenticatedUser authenticatedUser) {
        return cvRepository.findByUserIdOrderByCreatedAtDesc(authenticatedUser.id()).stream()
                .map(this::toResponse)
                .toList();
    }

    public CvFile getFile(AuthenticatedUser authenticatedUser, UUID publicId) {
        Cv cv = cvRepository.findByPublicIdAndUserId(publicId, authenticatedUser.id())
                .orElseThrow(CvNotFoundException::new);
        InputStream content = fileStorage.load(cv.getStorageKey());
        return new CvFile(cv.getFileName(), content);
    }

    @Override
    @Transactional
    public void deleteAllForUser(Long userId) {
        List<String> storageKeys = cvRepository.findStorageKeysByUserId(userId);
        if (storageKeys.isEmpty()) {
            return;
        }
        cvRepository.deleteAllByUserId(userId);

        // Files are deleted only after the (caller's) transaction commits: on rollback the rows
        // stay and still point to existing files. A failed delete leaves an orphan file, never
        // a row pointing to a missing file.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storageKeys.forEach(storageKey -> deleteStoredFile(userId, storageKey));
            }
        });
    }

    @Override
    public Optional<Long> findOwnedCvIdByUser(UUID publicId, Long userId) {
        return cvRepository.findIdByPublicIdAndUserId(publicId, userId);
    }

    @Override
    public Optional<UUID> findPublicIdById(Long cvId) {
        return cvRepository.findPublicIdById(cvId);
    }

    @Override
    public Optional<String> findOwnedCvContentByUser(Long cvId, Long userId) {
        return cvRepository.findContentByIdAndUserId(cvId, userId);
    }

    @Override
    public Map<Long, CvReference> findReferencesByIds(Collection<Long> cvIds) {
        if (cvIds.isEmpty()) {
            return Map.of();
        }
        return cvRepository.findReferencesByIds(cvIds).stream()
                .collect(Collectors.toMap(CvReference::id, Function.identity()));
    }

    private void deleteStoredFile(Long userId, String storageKey) {
        try {
            fileStorage.delete(storageKey);
        } catch (RuntimeException e) {
            log.warn("Could not delete stored file {} of user {} after deleting its cv", storageKey, userId, e);
        }
    }

    private CvResponse toResponse(Cv cv) {
        return new CvResponse(cv.getPublicId(), cv.getFileName(), cv.getCreatedAt());
    }
}
