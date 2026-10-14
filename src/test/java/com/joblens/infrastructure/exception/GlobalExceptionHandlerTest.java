package com.joblens.infrastructure.exception;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.authentication.domain.exception.EmailAlreadyExistsException;
import com.joblens.authentication.domain.exception.InvalidCredentialsException;
import com.joblens.authentication.domain.exception.RefreshTokenExpiredException;
import com.joblens.authentication.domain.exception.RefreshTokenNotFoundException;
import com.joblens.authentication.domain.exception.RefreshTokenRevokedException;
import com.joblens.infrastructure.config.ClockConfig;
import com.joblens.infrastructure.security.SecurityConfig;
import com.joblens.infrastructure.security.SecurityErrorHandler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GlobalExceptionHandlerTest.ThrowingController.class)
@Import({GlobalExceptionHandlerTest.ThrowingController.class, ErrorResponseFactory.class, ClockConfig.class,
        SecurityConfig.class, SecurityErrorHandler.class})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @Test
    void handleApplication_emailAlreadyExists_returns409EmailAlreadyExists() throws Exception {
        expectError(mockMvc.perform(get("/auth/test/throw/email-exists")), 409, ErrorCode.EMAIL_ALREADY_EXISTS);
    }

    @Test
    void handleApplication_invalidCredentials_returns401InvalidCredentials() throws Exception {
        expectError(mockMvc.perform(get("/auth/test/throw/invalid-credentials")), 401,
                ErrorCode.INVALID_CREDENTIALS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"refresh-expired", "refresh-not-found", "refresh-revoked"})
    void handleApplication_anyRefreshTokenException_returns401RefreshTokenInvalidWithDefaultMessage(String name)
            throws Exception {
        expectError(mockMvc.perform(get("/auth/test/throw/" + name)), 401, ErrorCode.REFRESH_TOKEN_INVALID);
    }

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    void handleApplication_anyErrorCode_returnsItsStatusAndDefaultMessage(ErrorCode code) throws Exception {
        expectError(mockMvc.perform(get("/auth/test/throw/application/" + code.name())),
                code.getStatus().value(), code);
    }

    @Test
    void handleAuthentication_authenticationException_returns401AccessTokenInvalid() throws Exception {
        expectError(mockMvc.perform(get("/auth/test/throw/authentication")), 401, ErrorCode.ACCESS_TOKEN_INVALID);
    }

    @Test
    void handleAccessDenied_accessDeniedException_returns403AccessDenied() throws Exception {
        expectError(mockMvc.perform(get("/auth/test/throw/access-denied")), 403, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void handleValidation_invalidBody_returns400WithFieldErrors() throws Exception {
        expectError(mockMvc.perform(post("/auth/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"amount\": -1}")),
                400, ErrorCode.VALIDATION_ERROR)
                .andExpect(jsonPath("$.details", hasSize(2)))
                .andExpect(jsonPath("$.details[*].field", containsInAnyOrder("name", "amount")))
                .andExpect(jsonPath("$.details[0].message").isNotEmpty());
    }

    @Test
    void handleUnreadable_malformedJson_returns400InvalidRequestBodyWithoutDetails() throws Exception {
        expectError(mockMvc.perform(post("/auth/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": ")),
                400, ErrorCode.INVALID_REQUEST_BODY)
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void handleMissingParam_missingRequiredParam_returns400MissingRequestParameter() throws Exception {
        expectError(mockMvc.perform(get("/auth/test/param")), 400, ErrorCode.MISSING_REQUEST_PARAMETER);
    }

    @Test
    void handleTypeMismatch_nonNumericParam_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(get("/auth/test/param").param("page", "abc")), 400,
                ErrorCode.INVALID_REQUEST_PARAMETER);
    }

    @Test
    void handleUnexpected_unexpectedException_returns500InternalErrorWithoutLeakingMessage() throws Exception {
        expectError(mockMvc.perform(get("/auth/test/throw/unexpected")), 500, ErrorCode.INTERNAL_ERROR);
    }

    @Test
    void handleUnexpected_frameworkErrorResponse_keepsFrameworkStatus() throws Exception {
        mockMvc.perform(post("/auth/test/param"))
                .andExpect(status().isMethodNotAllowed());
    }

    private ResultActions expectError(ResultActions result, int status, ErrorCode code) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code.name()))
                .andExpect(jsonPath("$.message").value(code.getDefaultMessage()))
                .andExpect(jsonPath("$.path").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    record ValidatedRequest(@NotBlank String name, @Positive int amount) {
    }

    // Under /auth/** so the real SecurityConfig lets requests through unauthenticated.
    @RestController
    @RequestMapping("/auth/test")
    static class ThrowingController {

        @GetMapping("/throw/email-exists")
        void emailExists() {
            throw new EmailAlreadyExistsException();
        }

        @GetMapping("/throw/invalid-credentials")
        void invalidCredentials() {
            throw new InvalidCredentialsException();
        }

        @GetMapping("/throw/refresh-expired")
        void refreshExpired() {
            throw new RefreshTokenExpiredException();
        }

        @GetMapping("/throw/refresh-not-found")
        void refreshNotFound() {
            throw new RefreshTokenNotFoundException();
        }

        @GetMapping("/throw/refresh-revoked")
        void refreshRevoked() {
            throw new RefreshTokenRevokedException();
        }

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
