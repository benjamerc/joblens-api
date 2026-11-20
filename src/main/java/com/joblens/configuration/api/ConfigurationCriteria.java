package com.joblens.configuration.api;

/**
 * Search criteria of a configuration, visible to other modules. Only jobPosition is always set.
 */
public record ConfigurationCriteria(String jobPosition, String description, String technologies,
                                    String excludedKeywords, String experience, String location,
                                    ConfigurationWorkMode workMode) {
}
