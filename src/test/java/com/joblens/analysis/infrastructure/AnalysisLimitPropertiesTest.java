package com.joblens.analysis.infrastructure;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class AnalysisLimitPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_minimumLimit_isValid() {
        assertThat(validator.validate(new AnalysisLimitProperties(1))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void validate_limitBelowOne_returnsViolationOnThatProperty(int maxPerUserPerDay) {
        assertThat(validator.validate(new AnalysisLimitProperties(maxPerUserPerDay)))
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("maxPerUserPerDay");
    }
}
