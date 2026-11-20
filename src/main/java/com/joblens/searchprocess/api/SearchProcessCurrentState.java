package com.joblens.searchprocess.api;

/**
 * Current state of a search process, visible to other modules. currentConfigurationId is null when
 * the process has no configuration assigned.
 */
public record SearchProcessCurrentState(boolean active, Long currentConfigurationId) {
}
