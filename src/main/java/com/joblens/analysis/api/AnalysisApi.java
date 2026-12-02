package com.joblens.analysis.api;

import java.util.Collection;

public interface AnalysisApi {

    /**
     * Deletes all the analyses of the given search processes. It takes a collection so the same query
     * serves both callers: deleting one search process passes its id alone, and deleting a user's
     * account passes the ids of all their search processes. Must run before those processes'
     * configurations and the user's CVs are deleted, because analysis references them.
     */
    void deleteAllForSearchProcesses(Collection<Long> searchProcessIds);

    /**
     * Deletes all the analyses of the given offers, in every search process. Used by the offer module's cleanup of
     * old offers, which must run it before deleting those offers, because analysis references them.
     */
    void deleteAllForOffers(Collection<Long> offerIds);
}
