package com.joblens.searchprocess.api;

import java.util.Optional;
import java.util.UUID;

public interface SearchProcessApi {

    /**
     * Deletes all the user's search processes. Must run before the user's CVs are deleted,
     * because a search process can reference a CV.
     */
    void deleteAllForUser(Long userId);

    /**
     * Finds the internal id of the user's search process with the given public id. Empty when it
     * does not exist or belongs to another user.
     */
    Optional<Long> findOwnedSearchProcessIdByUser(UUID publicId, Long userId);
}
