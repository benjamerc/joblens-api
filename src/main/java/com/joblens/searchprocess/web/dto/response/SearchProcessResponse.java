package com.joblens.searchprocess.web.dto.response;

import com.joblens.searchprocess.domain.entity.SearchProcessStatus;

import java.time.Instant;
import java.util.UUID;

public record SearchProcessResponse(
        UUID publicId,
        String name,
        String description,
        SearchProcessStatus status,
        UUID currentConfigurationPublicId,
        UUID cvPublicId,
        Instant createdAt,
        Instant updatedAt
) {
}
