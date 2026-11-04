package com.joblens.configuration.api;

import java.util.UUID;

/**
 * Lightweight reference to a configuration, visible to other modules.
 */
public record ConfigurationReference(Long id, UUID publicId, String name) {
}
