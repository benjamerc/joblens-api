package com.joblens.configuration.domain.service;

import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.configuration.domain.repository.ConfigurationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Implementation of ConfigurationApi, the entry point other modules use to query configurations.
 * <p>
 * It is a separate class, and not part of ConfigurationService, to avoid a circular dependency:
 * ConfigurationService depends on SearchProcessApi, and the searchprocess module depends on
 * ConfigurationApi. For that reason this class must depend only on repositories, never on
 * SearchProcessApi or ConfigurationService.
 */
@Service
@RequiredArgsConstructor
public class ConfigurationApiService implements ConfigurationApi {

    private final ConfigurationRepository configurationRepository;

    @Override
    @Transactional
    public void deleteAllForSearchProcesses(Collection<Long> searchProcessIds) {
        configurationRepository.deleteAllBySearchProcessIds(searchProcessIds);
    }

    @Override
    public Optional<Long> findOwnedConfigurationIdBySearchProcess(UUID publicId, Long searchProcessId) {
        return configurationRepository.findIdByPublicIdAndSearchProcessId(publicId, searchProcessId);
    }

    @Override
    public Optional<UUID> findPublicIdById(Long configurationId) {
        return configurationRepository.findPublicIdById(configurationId);
    }

    @Override
    public Map<Long, ConfigurationReference> findReferencesByIds(Collection<Long> configurationIds) {
        if (configurationIds.isEmpty()) {
            return Map.of();
        }
        return configurationRepository.findReferencesByIds(configurationIds).stream()
                .collect(Collectors.toMap(ConfigurationReference::id, Function.identity()));
    }
}
