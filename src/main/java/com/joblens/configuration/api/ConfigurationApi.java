package com.joblens.configuration.api;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface ConfigurationApi {

    /**
     * Deletes all the configurations of the given search processes. It takes a collection so the
     * same query serves both callers: deleting one search process passes its id alone, and deleting
     * a user's account passes the ids of all their search processes. Must run after those
     * processes' current configuration is set to null and after every row referencing their
     * configurations (search_process_offer, analysis) is deleted, because of the foreign keys.
     */
    void deleteAllForSearchProcesses(Collection<Long> searchProcessIds);

    /**
     * Finds the internal id of the search process's configuration with the given public id. Empty
     * when it does not exist or belongs to another search process.
     */
    Optional<Long> findOwnedConfigurationIdBySearchProcess(UUID publicId, Long searchProcessId);

    /**
     * Finds the public id of the configuration with the given internal id. Empty when it does not exist.
     */
    Optional<UUID> findPublicIdById(Long configurationId);
}
