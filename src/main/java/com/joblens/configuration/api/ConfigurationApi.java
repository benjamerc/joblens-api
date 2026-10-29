package com.joblens.configuration.api;

import java.util.Optional;
import java.util.UUID;

public interface ConfigurationApi {

    /**
     * Finds the internal id of the search process's configuration with the given public id. Empty
     * when it does not exist or belongs to another search process.
     */
    Optional<Long> findOwnedConfigurationIdBySearchProcess(UUID publicId, Long searchProcessId);
}
