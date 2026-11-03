package com.joblens.configuration.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.domain.entity.Configuration;
import com.joblens.configuration.domain.entity.WorkMode;
import com.joblens.configuration.domain.exception.ConfigurationNotFoundException;
import com.joblens.configuration.domain.exception.SearchProcessForConfigurationNotFoundException;
import com.joblens.configuration.domain.repository.ConfigurationRepository;
import com.joblens.configuration.web.dto.response.ConfigurationResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConfigurationService {

    private final ConfigurationRepository configurationRepository;
    private final SearchProcessApi searchProcessApi;

    public ConfigurationResponse create(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId, String name,
                                        String description, String jobPosition, String excludedKeywords,
                                        String technologies, String experience, String location,
                                        WorkMode workMode) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForConfigurationNotFoundException::new);
        Configuration savedConfiguration = configurationRepository.save(new Configuration(
                searchProcessId,
                name.strip(),
                normalizeOptional(description),
                jobPosition.strip(),
                normalizeCsv(excludedKeywords),
                normalizeCsv(technologies),
                normalizeOptional(experience),
                normalizeOptional(location),
                workMode));
        return toResponse(savedConfiguration);
    }

    public List<ConfigurationResponse> list(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForConfigurationNotFoundException::new);
        return configurationRepository.findBySearchProcessIdOrderByCreatedAtDesc(searchProcessId).stream()
                .map(this::toResponse)
                .toList();
    }

    public ConfigurationResponse get(AuthenticatedUser authenticatedUser, UUID searchProcessPublicId,
                                     UUID configurationPublicId) {
        Long searchProcessId = searchProcessApi
                .findOwnedSearchProcessIdByUser(searchProcessPublicId, authenticatedUser.id())
                .orElseThrow(SearchProcessForConfigurationNotFoundException::new);
        return configurationRepository.findByPublicIdAndSearchProcessId(configurationPublicId, searchProcessId)
                .map(this::toResponse)
                .orElseThrow(ConfigurationNotFoundException::new);
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private String normalizeCsv(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Set<String> seenElements = new HashSet<>();
        List<String> elements = new ArrayList<>();
        for (String element : value.split(",")) {
            String strippedElement = element.strip();
            if (!strippedElement.isEmpty() && seenElements.add(strippedElement.toLowerCase(Locale.ROOT))) {
                elements.add(strippedElement);
            }
        }
        return elements.isEmpty() ? null : String.join(", ", elements);
    }

    private ConfigurationResponse toResponse(Configuration configuration) {
        return new ConfigurationResponse(
                configuration.getPublicId(),
                configuration.getName(),
                configuration.getDescription(),
                configuration.getJobPosition(),
                configuration.getExcludedKeywords(),
                configuration.getTechnologies(),
                configuration.getExperience(),
                configuration.getLocation(),
                configuration.getWorkMode(),
                configuration.getCreatedAt());
    }
}
