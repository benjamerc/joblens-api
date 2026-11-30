package com.joblens.searchprocess.api;

/**
 * Published when a search process gets its first configuration, after the transaction commits.
 * Replacing a configuration or resuming a paused process does not publish it.
 */
public record SearchProcessActivated(Long searchProcessId, Long userId) {
}
