package com.joblens.offer.infrastructure;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param maxPerUserPerDay manual re-evaluations (Groq calls) a user may trigger in any rolling 24-hour window
 */
@Validated
@ConfigurationProperties(prefix = "app.offer.evaluation")
public record EvaluationLimitProperties(
        @Positive int maxPerUserPerDay
) {
}
