package com.joblens.searchprocess.api;

public interface SearchProcessApi {

    /**
     * Deletes all the user's search processes. Must run before the user's CVs are deleted,
     * because a search process can reference a CV.
     */
    void deleteAllForUser(Long userId);
}
