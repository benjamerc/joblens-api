package com.joblens.infrastructure.exception;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.support.ApiErrorAssertions;
import com.joblens.support.ImportWebSecurity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GlobalExceptionHandlerTest.ThrowingController.class)
@ImportWebSecurity
@Import(GlobalExceptionHandlerTest.ThrowingController.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    void handleApplication_anyErrorCode_returnsItsStatusAndDefaultMessage(ErrorCode code) throws Exception {
        expectError(mockMvc.perform(get("/api/v1/auth/test/throw/application/" + code.name())),
                code.getStatus().value(), code);
    }

    @Test
    void handleAuthentication_authenticationException_returns401AccessTokenInvalid() throws Exception {
        expectError(mockMvc.perform(get("/api/v1/auth/test/throw/authentication")), 401, ErrorCode.ACCESS_TOKEN_INVALID);
    }

    @Test
    void handleAccessDenied_accessDeniedException_returns403AccessDenied() throws Exception {
        expectError(mockMvc.perform(get("/api/v1/auth/test/throw/access-denied")), 403, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void handleValidation_invalidBody_returns400WithFieldErrors() throws Exception {
        expectError(mockMvc.perform(post("/api/v1/auth/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"amount\": -1}")),
                400, ErrorCode.VALIDATION_ERROR)
                .andExpect(jsonPath("$.details", hasSize(2)))
                .andExpect(jsonPath("$.details[*].field", containsInAnyOrder("name", "amount")))
                .andExpect(jsonPath("$.details[*].message",
                        containsInAnyOrder("name is required", "amount must be positive")));
    }

    @Test
    void handleUnreadable_malformedJson_returns400InvalidRequestBodyWithoutDetails() throws Exception {
        expectError(mockMvc.perform(post("/api/v1/auth/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": ")),
                400, ErrorCode.INVALID_REQUEST_BODY)
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void handleMissingParam_missingRequiredParam_returns400MissingRequestParameter() throws Exception {
        expectError(mockMvc.perform(get("/api/v1/auth/test/param")), 400, ErrorCode.MISSING_REQUEST_PARAMETER);
    }

    @Test
    void handleTypeMismatch_nonNumericParam_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(get("/api/v1/auth/test/param").param("page", "abc")), 400,
                ErrorCode.INVALID_REQUEST_PARAMETER);
    }

    @Test
    void handleUnexpected_unexpectedException_returns500InternalErrorWithoutLeakingMessage() throws Exception {
        expectError(mockMvc.perform(get("/api/v1/auth/test/throw/unexpected")), 500, ErrorCode.INTERNAL_ERROR);
    }

    @Test
    void handleUnexpected_frameworkErrorResponse_keepsFrameworkStatus() throws Exception {
        mockMvc.perform(post("/api/v1/auth/test/param"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, "GET"));
    }

    private ResultActions expectError(ResultActions result, int status, ErrorCode code) throws Exception {
        return ApiErrorAssertions.expectError(result, status, code.name(), code.getDefaultMessage(),
                result.andReturn().getRequest().getRequestURI());
    }

    record ValidatedRequest(@NotBlank(message = "name is required") String name,
                            @Positive(message = "amount must be positive") int amount) {
    }

    // Under /auth/** so the real SecurityConfig lets requests through unauthenticated.
    @RestController
    @RequestMapping("/auth/test")
    static class ThrowingController {

        @GetMapping("/throw/application/{code}")
        void application(@PathVariable ErrorCode code) {
            throw new ApplicationException(code, "internal detail that must not leak") {
            };
        }

        @GetMapping("/throw/authentication")
        void authentication() {
            throw new BadCredentialsException("bad token");
        }

        @GetMapping("/throw/access-denied")
        void accessDenied() {
            throw new AccessDeniedException("nope");
        }

        @GetMapping("/throw/unexpected")
        void unexpected() {
            throw new IllegalStateException("sensitive internal detail");
        }

        @PostMapping("/validate")
        void validate(@Valid @RequestBody ValidatedRequest request) {
        }

        @GetMapping("/param")
        void param(@RequestParam int page) {
        }
    }
}
