package com.joblens.cv.api;

public interface CvApi {

    /**
     * Deletes all the user's CVs. Stored files are removed after the transaction commits;
     * failures there are logged and never thrown.
     */
    void deleteAllForUser(Long userId);
}
