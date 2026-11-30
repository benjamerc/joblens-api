package com.joblens.searchprocess.infrastructure;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.search-process")
public record SearchProcessProperties(
        @Positive int maxPerUser
) {
}
