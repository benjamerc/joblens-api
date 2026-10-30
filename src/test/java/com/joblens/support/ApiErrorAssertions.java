package com.joblens.support;

import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks the error body built by GlobalExceptionHandler.
 */
public final class ApiErrorAssertions {

    private static final String ISO_INSTANT_UTC = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z";

    private ApiErrorAssertions() {
    }

    public static void expectUnauthorized(ResultActions result, String path) throws Exception {
        expectError(result, 401, "ACCESS_TOKEN_INVALID", "The access token is invalid or has expired", path);
    }

    public static ResultActions expectValidationError(ResultActions result, String path) throws Exception {
        return expectError(result, 400, "VALIDATION_ERROR", "Validation failed for the request", path);
    }

    public static ResultActions expectError(ResultActions result, int status, String code, String message,
                                            String path) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.timestamp", matchesPattern(ISO_INSTANT_UTC)));
    }
}
