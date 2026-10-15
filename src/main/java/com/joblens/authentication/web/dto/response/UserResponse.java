package com.joblens.authentication.web.dto.response;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID publicId,
        String email,
        Instant createdAt,
        Instant updatedAt
) {
}
