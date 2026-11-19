package com.joblens.offer.infrastructure.groq;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;

/**
 * @param model        used to normalize offers (experience and location)
 * @param scoringModel used to score offers against the search criteria
 * @param apiKey not validated, so the application starts without {@code GROQ_API_KEY}; Groq rejects the call instead
 */
@Validated
@ConfigurationProperties(prefix = "app.offer.groq")
public record GroqProperties(
        @NotNull URI baseUrl,
        @NotBlank String model,
        @NotBlank String scoringModel,
        String apiKey,
        @NotBlank String reasoningEffort,
        @NotNull Duration requestTimeout
) {
}
