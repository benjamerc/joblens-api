package com.joblens.offer.infrastructure.groq;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import java.net.URI;
import java.time.Duration;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GroqPropertiesTest {

    private static final URI BASE_URL = URI.create("https://api.groq.com/openai/v1");
    private static final String MODEL = "openai/gpt-oss-120b";
    private static final String SCORING_MODEL = "openai/gpt-oss-20b";
    private static final String API_KEY = "test-api-key";
    private static final String REASONING_EFFORT = "low";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_validProperties_isValid() {
        assertThat(validator.validate(withApiKey(API_KEY))).isEmpty();
    }

    // api key

    @ParameterizedTest
    @NullAndEmptySource
    void validate_apiKeyMissing_isValid(String apiKey) {
        assertThat(validator.validate(withApiKey(apiKey))).isEmpty();
    }

    // other constraints

    @ParameterizedTest
    @MethodSource("invalidProperties")
    void validate_invalidValue_returnsViolationOnThatProperty(GroqProperties properties, String expectedPath) {
        assertThat(violatedPaths(properties)).containsExactly(expectedPath);
    }

    private static Stream<Arguments> invalidProperties() {
        return Stream.of(
                Arguments.of(new GroqProperties(null, MODEL, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT), "baseUrl"),
                Arguments.of(new GroqProperties(BASE_URL, null, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT), "model"),
                Arguments.of(new GroqProperties(BASE_URL, "  ", SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT), "model"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, null, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT), "scoringModel"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, "  ", API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT), "scoringModel"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, null,
                        REQUEST_TIMEOUT), "reasoningEffort"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, "",
                        REQUEST_TIMEOUT), "reasoningEffort"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        null), "requestTimeout")
        );
    }

    private Stream<String> violatedPaths(GroqProperties properties) {
        return validator.validate(properties).stream().map(violation -> violation.getPropertyPath().toString());
    }

    private static GroqProperties withApiKey(String apiKey) {
        return new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, apiKey, REASONING_EFFORT, REQUEST_TIMEOUT);
    }
}
