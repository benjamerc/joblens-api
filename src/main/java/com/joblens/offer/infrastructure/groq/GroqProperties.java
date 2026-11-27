package com.joblens.offer.infrastructure.groq;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;
import java.util.List;

/**
 * @param model        used to normalize offers (experience and location)
 * @param scoringModel used to score offers against the search criteria
 * @param apiKey not validated, so the application starts without {@code GROQ_API_KEY}; Groq rejects the call instead
 * @param maxAttempts   attempts per call on HTTP 429, the first one included
 * @param retryDelays   wait before each retry when Groq sends no {@code Retry-After}; the last one is reused when
 *                      there are more retries than delays
 * @param maxRetryDelay a wait above it (from {@code Retry-After} or the defaults) fails the call without retrying
 */
@Validated
@ConfigurationProperties(prefix = "app.offer.groq")
public record GroqProperties(
        @NotNull URI baseUrl,
        @NotBlank String model,
        @NotBlank String scoringModel,
        String apiKey,
        @NotBlank String reasoningEffort,
        @NotNull Duration requestTimeout,
        @Positive int maxAttempts,
        @NotEmpty List<@NotNull Duration> retryDelays,
        @NotNull Duration maxRetryDelay
) {
}
