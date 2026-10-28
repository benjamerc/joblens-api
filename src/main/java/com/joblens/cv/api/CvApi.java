package com.joblens.cv.api;

import java.util.Optional;
import java.util.UUID;

public interface CvApi {

    /**
     * Deletes all the user's CVs. Stored files are removed after the transaction commits;
     * failures there are logged and never thrown.
     */
    void deleteAllForUser(Long userId);

    /**
     * Finds the internal id of the user's CV with the given public id. Empty when it does not
     * exist or belongs to another user.
     */
    Optional<Long> findOwnedCvIdByUser(UUID publicId, Long userId);

    /**
     * Finds the public id of the CV with the given internal id. Empty when it does not exist.
     */
    Optional<UUID> findPublicIdById(Long cvId);
}
