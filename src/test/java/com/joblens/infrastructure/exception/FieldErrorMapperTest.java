package com.joblens.infrastructure.exception;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

import static org.assertj.core.api.Assertions.assertThat;

class FieldErrorMapperTest {

    @Test
    void from_noErrors_returnsEmptyList() {
        assertThat(FieldErrorMapper.from(bindingResult())).isEmpty();
    }

    @Test
    void from_fieldErrors_mapsFieldAndDefaultMessageInOrder() {
        BindingResult result = bindingResult();
        result.addError(new FieldError("request", "email", "must be a well-formed email address"));
        result.addError(new FieldError("request", "password", "size must be between 8 and 72"));

        assertThat(FieldErrorMapper.from(result)).containsExactly(
                new ApiFieldError("email", "must be a well-formed email address"),
                new ApiFieldError("password", "size must be between 8 and 72"));
    }

    @Test
    void from_globalError_ignoresIt() {
        BindingResult result = bindingResult();
        result.addError(new ObjectError("request", "global error"));

        assertThat(FieldErrorMapper.from(result)).isEmpty();
    }

    private static BindingResult bindingResult() {
        return new BeanPropertyBindingResult(new Object(), "request");
    }
}
