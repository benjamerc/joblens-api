package com.joblens.offer.api;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface OfferApi {

    /**
     * Deletes all the offer data of the given search processes: their favourite offers and their
     * evaluated offers (search_process_offer). The offers themselves are kept, because they are
     * shared by all users. It takes a collection so the same query serves both callers: deleting one
     * search process passes its id alone, and deleting a user's account passes the ids of all their
     * search processes. Must run before those processes' configurations are deleted, because
     * search_process_offer references them.
     */
    void deleteAllForSearchProcesses(Collection<Long> searchProcessIds);

    /**
     * Finds the offer with the given public id, only if the search process has at least one evaluation of it.
     * Internal lookup: it does not check which user owns the process.
     */
    Optional<OfferData> findEvaluatedOffer(Long searchProcessId, UUID offerPublicId);
}
