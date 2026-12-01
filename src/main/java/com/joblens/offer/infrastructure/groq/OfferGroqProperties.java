package com.joblens.offer.infrastructure.groq;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param model        used to normalize offers (experience and location)
 * @param scoringModel used to score offers against the search criteria
 */
@Validated
@ConfigurationProperties(prefix = "app.offer.groq")
public record OfferGroqProperties(
        @NotBlank String model,
        @NotBlank String scoringModel
) {
}
