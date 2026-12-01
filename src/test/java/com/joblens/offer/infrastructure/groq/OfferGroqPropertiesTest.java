package com.joblens.offer.infrastructure.groq;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class OfferGroqPropertiesTest {

    private static final String MODEL = "openai/gpt-oss-120b";
    private static final String SCORING_MODEL = "openai/gpt-oss-20b";

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_validProperties_isValid() {
        assertThat(validator.validate(new OfferGroqProperties(MODEL, SCORING_MODEL))).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("invalidProperties")
    void validate_invalidValue_returnsViolationOnThatProperty(OfferGroqProperties properties, String expectedPath) {
        assertThat(validator.validate(properties).stream().map(violation -> violation.getPropertyPath().toString()))
                .containsExactly(expectedPath);
    }

    private static Stream<Arguments> invalidProperties() {
        return Stream.of(
                Arguments.of(new OfferGroqProperties(null, SCORING_MODEL), "model"),
                Arguments.of(new OfferGroqProperties("  ", SCORING_MODEL), "model"),
                Arguments.of(new OfferGroqProperties(MODEL, null), "scoringModel"),
                Arguments.of(new OfferGroqProperties(MODEL, "  "), "scoringModel")
        );
    }
}
