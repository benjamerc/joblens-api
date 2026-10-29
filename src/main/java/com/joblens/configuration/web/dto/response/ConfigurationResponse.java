package com.joblens.configuration.web.dto.response;

import com.joblens.configuration.domain.entity.WorkMode;

import java.time.Instant;
import java.util.UUID;

public record ConfigurationResponse(
        UUID publicId,
        String name,
        String description,
        String jobPosition,
        String excludedKeywords,
        String technologies,
        String experience,
        String location,
        WorkMode workMode,
        Instant createdAt
) {
}
