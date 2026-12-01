package com.joblens.searchprocess.api;

import java.util.List;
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

    /**
     * Finds whether the search process with the given internal id is active, the id of its
     * current configuration and the id of its CV (each null when it has none). Empty when the process
     * does not exist.
     * Internal lookup: unlike findOwnedSearchProcessIdByUser, it does not check which user owns the
     * process.
     */
    Optional<SearchProcessCurrentState> findCurrentStateById(Long searchProcessId);

    /**
     * Finds the internal ids of all active search processes, of every user, ordered by id.
     */
    List<Long> findActiveProcessIds();
}
