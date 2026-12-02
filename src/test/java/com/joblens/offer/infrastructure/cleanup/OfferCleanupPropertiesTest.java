package com.joblens.offer.infrastructure.cleanup;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Duration;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class OfferCleanupPropertiesTest {

    private static final String CRON = "0 0 4 * * *";
    private static final Duration RETENTION = Duration.ofDays(365);

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_validProperties_isValid() {
        assertThat(validator.validate(new OfferCleanupProperties(true, CRON, RETENTION, 500))).isEmpty();
    }

    @Test
    void validate_disabled_isValid() {
        assertThat(validator.validate(new OfferCleanupProperties(false, CRON, RETENTION, 500))).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("invalidProperties")
    void validate_invalidValue_returnsViolationOnThatProperty(OfferCleanupProperties properties,
                                                              String expectedPath) {
        assertThat(violatedPaths(properties)).containsExactly(expectedPath);
    }

    private static Stream<Arguments> invalidProperties() {
        return Stream.of(
                Arguments.of(new OfferCleanupProperties(true, null, RETENTION, 500), "cron"),
                Arguments.of(new OfferCleanupProperties(true, " ", RETENTION, 500), "cron"),
                Arguments.of(new OfferCleanupProperties(true, CRON, null, 500), "retention"),
                Arguments.of(new OfferCleanupProperties(true, CRON, RETENTION, 0), "batchSize"),
                Arguments.of(new OfferCleanupProperties(true, CRON, RETENTION, -1), "batchSize")
        );
    }

    private Stream<String> violatedPaths(OfferCleanupProperties properties) {
        return validator.validate(properties).stream().map(violation -> violation.getPropertyPath().toString());
    }
}
