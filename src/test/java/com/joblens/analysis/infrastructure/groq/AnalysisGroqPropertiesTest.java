package com.joblens.analysis.infrastructure.groq;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class AnalysisGroqPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_validProperties_isValid() {
        assertThat(validator.validate(new AnalysisGroqProperties("openai/gpt-oss-120b"))).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void validate_blankModel_returnsViolationOnThatProperty(String model) {
        assertThat(validator.validate(new AnalysisGroqProperties(model)))
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("model");
    }
}
