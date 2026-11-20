package com.joblens.offer.infrastructure.getonboard;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class IngestionPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_validProperties_isValid() {
        assertThat(validator.validate(new IngestionProperties(20, Duration.ofSeconds(15)))).isEmpty();
    }

    @Test
    void validate_maxOffersPerRun0_returnsMaxOffersPerRunViolation() {
        assertThat(violatedPaths(new IngestionProperties(0, Duration.ofSeconds(15))))
                .containsExactly("maxOffersPerRun");
    }

    @Test
    void validate_nullDelayBetweenOffers_returnsDelayBetweenOffersViolation() {
        assertThat(violatedPaths(new IngestionProperties(20, null))).containsExactly("delayBetweenOffers");
    }

    private Stream<String> violatedPaths(IngestionProperties properties) {
        return validator.validate(properties).stream().map(violation -> violation.getPropertyPath().toString());
    }
}
