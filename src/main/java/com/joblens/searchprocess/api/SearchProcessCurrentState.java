package com.joblens.searchprocess.api;

/**
 * Current state of a search process, visible to other modules. currentConfigurationId is null when
 * the process has no configuration assigned, and cvId when it has no CV.
 */
public record SearchProcessCurrentState(boolean active, Long currentConfigurationId, Long cvId) {
}
