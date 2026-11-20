package com.joblens.configuration.api;

/**
 * Work mode of a configuration, visible to other modules. Mirrors the domain WorkMode, which stays
 * internal to the configuration module.
 */
public enum ConfigurationWorkMode {
    REMOTE,
    HYBRID,
    ONSITE
}
