package com.joblens.infrastructure.exception;

import lombok.experimental.UtilityClass;
import org.springframework.validation.BindingResult;

import java.util.List;

@UtilityClass
public class FieldErrorMapper {

    public List<ApiFieldError> from(BindingResult result) {
        return result.getFieldErrors().stream()
                .map(fe -> new ApiFieldError(fe.getField(), fe.getDefaultMessage()))
                .toList();
    }
}
