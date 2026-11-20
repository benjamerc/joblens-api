package com.joblens.offer.infrastructure.getonboard;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Duration;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class IngestionPropertiesTest {

    private static final Duration DELAY_BETWEEN_OFFERS = Duration.ofSeconds(15);
    private static final Duration INTERVAL = Duration.ofHours(6);
    private static final Duration INITIAL_DELAY = Duration.ofMinutes(1);

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_validProperties_isValid() {
        assertThat(validator.validate(
                new IngestionProperties(20, DELAY_BETWEEN_OFFERS, true, INTERVAL, INITIAL_DELAY))).isEmpty();
    }

    @Test
    void validate_disabled_isValid() {
        assertThat(validator.validate(
                new IngestionProperties(20, DELAY_BETWEEN_OFFERS, false, INTERVAL, INITIAL_DELAY))).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("invalidProperties")
    void validate_invalidValue_returnsViolationOnThatProperty(IngestionProperties properties, String expectedPath) {
        assertThat(violatedPaths(properties)).containsExactly(expectedPath);
    }

    private static Stream<Arguments> invalidProperties() {
        return Stream.of(
                Arguments.of(new IngestionProperties(0, DELAY_BETWEEN_OFFERS, true, INTERVAL, INITIAL_DELAY),
                        "maxOffersPerRun"),
                Arguments.of(new IngestionProperties(20, null, true, INTERVAL, INITIAL_DELAY),
                        "delayBetweenOffers"),
                Arguments.of(new IngestionProperties(20, DELAY_BETWEEN_OFFERS, true, null, INITIAL_DELAY),
                        "interval"),
                Arguments.of(new IngestionProperties(20, DELAY_BETWEEN_OFFERS, true, INTERVAL, null),
                        "initialDelay")
        );
    }

    private Stream<String> violatedPaths(IngestionProperties properties) {
        return validator.validate(properties).stream().map(violation -> violation.getPropertyPath().toString());
    }
}
