package com.joblens.cv.infrastructure;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.cv")
public record CvProperties(
        @NotNull DataSize maxFileSize,
        @Positive int maxPages,
        @Positive int maxTextLength,
        @Positive int maxPerUser
) {
}
