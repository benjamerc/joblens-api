package com.joblens.offer.infrastructure.getonboard;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param maxPerUserPerDay immediate ingestions (after a process's first configuration) a user may trigger in any
 *                         rolling 24-hour window; the periodic cycle is not limited
 */
@Validated
@ConfigurationProperties(prefix = "app.offer.immediate-ingestion")
public record ImmediateIngestionLimitProperties(
        @Positive int maxPerUserPerDay
) {
}
