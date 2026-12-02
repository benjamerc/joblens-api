package com.joblens.offer.infrastructure.cleanup;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @param enabled   when false, the cleanup job does not exist
 * @param cron      when the cleanup runs (Spring cron expression, server time zone)
 * @param retention how long an offer is kept, counted from when it was stored in the database (its created_at),
 *                  not from its publication date; an offer with an evaluation received within the
 *                  retention is kept too
 * @param batchSize how many offers are deleted in each transaction
 */
@Validated
@ConfigurationProperties(prefix = "app.offer.cleanup")
public record OfferCleanupProperties(
        boolean enabled,
        @NotBlank String cron,
        @NotNull Duration retention,
        @Positive int batchSize
) {
}
