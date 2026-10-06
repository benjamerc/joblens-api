package com.joblens.authentication.api;

import java.util.UUID;

/**
 * Identity of the authenticated user, visible to other modules.
 */
public record AuthenticatedUser(Long id, UUID publicId) {
}
