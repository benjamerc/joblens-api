package com.joblens.offer.api;

import java.util.Collection;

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
}
