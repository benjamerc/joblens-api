package com.joblens.analysis.infrastructure;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param maxPerUserPerDay analyses (Groq calls) a user may trigger in any rolling 24-hour window
 */
@Validated
@ConfigurationProperties(prefix = "app.analysis")
public record AnalysisLimitProperties(
        @Positive int maxPerUserPerDay
) {
}
