package com.joblens.offer.infrastructure.getonboard;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @param maxOffersPerRun    how many offers one run may send to the LLM, whether the calls succeed or fail
 * @param delayBetweenOffers wait after each offer that called the LLM; an estimate for Groq's limit of
 *                           8K tokens per minute per model, to be tuned
 */
@Validated
@ConfigurationProperties(prefix = "app.offer.ingestion")
public record IngestionProperties(
        @Positive int maxOffersPerRun,
        @NotNull Duration delayBetweenOffers
) {
}
