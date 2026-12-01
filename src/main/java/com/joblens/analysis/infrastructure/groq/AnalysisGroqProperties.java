package com.joblens.analysis.infrastructure.groq;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param model used to analyze offers against the search criteria and the CV
 */
@Validated
@ConfigurationProperties(prefix = "app.analysis.groq")
public record AnalysisGroqProperties(
        @NotBlank String model
) {
}
