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
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GroqPropertiesTest {

    private static final URI BASE_URL = URI.create("https://api.groq.com/openai/v1");
    private static final String MODEL = "openai/gpt-oss-120b";
    private static final String SCORING_MODEL = "openai/gpt-oss-20b";
    private static final String API_KEY = "test-api-key";
    private static final String REASONING_EFFORT = "low";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final int MAX_ATTEMPTS = 3;
    private static final List<Duration> RETRY_DELAYS = List.of(Duration.ofSeconds(2), Duration.ofSeconds(4));
    private static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);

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
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "baseUrl"),
                Arguments.of(new GroqProperties(BASE_URL, null, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "model"),
                Arguments.of(new GroqProperties(BASE_URL, "  ", SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "model"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, null, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "scoringModel"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, "  ", API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "scoringModel"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, null,
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "reasoningEffort"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, "",
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "reasoningEffort"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        null, MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY), "requestTimeout"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT, 0, RETRY_DELAYS, MAX_RETRY_DELAY), "maxAttempts"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, List.of(), MAX_RETRY_DELAY), "retryDelays"),
                Arguments.of(new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, API_KEY, REASONING_EFFORT,
                        REQUEST_TIMEOUT, MAX_ATTEMPTS, RETRY_DELAYS, null), "maxRetryDelay")
        );
    }

    private Stream<String> violatedPaths(GroqProperties properties) {
        return validator.validate(properties).stream().map(violation -> violation.getPropertyPath().toString());
    }

    private static GroqProperties withApiKey(String apiKey) {
        return new GroqProperties(BASE_URL, MODEL, SCORING_MODEL, apiKey, REASONING_EFFORT, REQUEST_TIMEOUT,
                MAX_ATTEMPTS, RETRY_DELAYS, MAX_RETRY_DELAY);
    }
}
