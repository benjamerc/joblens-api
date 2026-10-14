package com.joblens.authentication.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.authentication.domain.exception.EmailAlreadyExistsException;
import com.joblens.authentication.domain.exception.InvalidCredentialsException;
import com.joblens.authentication.domain.exception.RefreshTokenExpiredException;
import com.joblens.authentication.domain.exception.RefreshTokenNotFoundException;
import com.joblens.authentication.domain.exception.RefreshTokenRevokedException;
import com.joblens.authentication.domain.service.AuthService;
import com.joblens.infrastructure.config.ClockConfig;
import com.joblens.infrastructure.exception.ErrorResponseFactory;
import com.joblens.infrastructure.security.SecurityConfig;
import com.joblens.infrastructure.security.SecurityErrorHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, SecurityErrorHandler.class, ErrorResponseFactory.class, ClockConfig.class})
class AuthControllerTest {

    private static final String EMAIL = "user@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String CREDENTIALS_JSON = """
            {"email": "user@example.com", "password": "secret-password"}
            """;
    private static final String REFRESH_JSON = """
            {"refreshToken": "old-refresh"}
            """;
    private static final AuthService.AuthTokens TOKENS =
            new AuthService.AuthTokens("access-token", "new-refresh", 900L);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    // register

    @Test
    void register_validRequest_returns201WithEmptyBody() throws Exception {
        postJson("/auth/register", CREDENTIALS_JSON)
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        verify(authService).register(EMAIL, PASSWORD);
    }

    @Test
    void register_existingEmail_returns409EmailAlreadyExists() throws Exception {
        doThrow(new EmailAlreadyExistsException()).when(authService).register(EMAIL, PASSWORD);

        expectError(postJson("/auth/register", CREDENTIALS_JSON), 409, "EMAIL_ALREADY_EXISTS",
                "This email is already registered", "/auth/register");
    }

    @Test
    void register_invalidEmail_returns400WithEmailFieldError() throws Exception {
        expectValidationError(postJson("/auth/register", """
                {"email": "not-an-email", "password": "secret-password"}
                """), "/auth/register")
                .andExpect(jsonPath("$.details[*].field", hasItem("email")));

        verifyNoInteractions(authService);
    }

    @Test
    void register_passwordShorterThan8_returns400WithPasswordFieldError() throws Exception {
        expectValidationError(postJson("/auth/register", """
                {"email": "user@example.com", "password": "1234567"}
                """), "/auth/register")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        verifyNoInteractions(authService);
    }

    @Test
    void register_passwordLongerThan72_returns400WithPasswordFieldError() throws Exception {
        expectValidationError(postJson("/auth/register", """
                {"email": "user@example.com", "password": "%s"}
                """.formatted("a".repeat(73))), "/auth/register")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        verifyNoInteractions(authService);
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 72})
    void register_passwordAtLengthBoundary_returns201(int length) throws Exception {
        String password = "a".repeat(length);

        postJson("/auth/register", """
                {"email": "user@example.com", "password": "%s"}
                """.formatted(password))
                .andExpect(status().isCreated());

        verify(authService).register(EMAIL, password);
    }

    @Test
    void register_blankFields_returns400WithBothFieldErrors() throws Exception {
        expectValidationError(postJson("/auth/register", """
                {"email": "", "password": ""}
                """), "/auth/register")
                .andExpect(jsonPath("$.details[*].field", hasItems("email", "password")));

        verifyNoInteractions(authService);
    }

    @Test
    void register_missingFields_returns400WithBothFieldErrors() throws Exception {
        expectValidationError(postJson("/auth/register", "{}"), "/auth/register")
                .andExpect(jsonPath("$.details[*].field", hasItems("email", "password")));
    }

    @Test
    void register_malformedJson_returns400InvalidRequestBody() throws Exception {
        expectError(postJson("/auth/register", "{\"email\": "), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/auth/register")
                .andExpect(jsonPath("$.details").doesNotExist());

        verifyNoInteractions(authService);
    }

    @Test
    void register_emptyBody_returns400InvalidRequestBody() throws Exception {
        expectError(postJson("/auth/register", ""), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/auth/register");
    }

    // login

    @Test
    void login_validCredentials_returns200WithTokens() throws Exception {
        when(authService.login(EMAIL, PASSWORD)).thenReturn(TOKENS);

        postJson("/auth/login", CREDENTIALS_JSON)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"))
                .andExpect(jsonPath("$.expiresIn").value(900));
    }

    @Test
    void login_invalidCredentials_returns401InvalidCredentials() throws Exception {
        when(authService.login(EMAIL, PASSWORD)).thenThrow(new InvalidCredentialsException());

        expectError(postJson("/auth/login", CREDENTIALS_JSON), 401, "INVALID_CREDENTIALS",
                "Invalid email or password", "/auth/login");
    }

    @Test
    void login_invalidEmail_returns400WithEmailFieldError() throws Exception {
        expectValidationError(postJson("/auth/login", """
                {"email": "not-an-email", "password": "secret-password"}
                """), "/auth/login")
                .andExpect(jsonPath("$.details[*].field", hasItem("email")));

        verifyNoInteractions(authService);
    }

    @Test
    void login_shortPassword_doesNotApplyMinSizeConstraint() throws Exception {
        when(authService.login(EMAIL, "short")).thenThrow(new InvalidCredentialsException());

        postJson("/auth/login", """
                {"email": "user@example.com", "password": "short"}
                """)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_passwordLongerThan72_returns400WithPasswordFieldError() throws Exception {
        expectValidationError(postJson("/auth/login", """
                {"email": "user@example.com", "password": "%s"}
                """.formatted("a".repeat(73))), "/auth/login")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        verifyNoInteractions(authService);
    }

    @Test
    void login_passwordOf72_reachesService() throws Exception {
        String password = "a".repeat(72);
        when(authService.login(EMAIL, password)).thenReturn(TOKENS);

        postJson("/auth/login", """
                {"email": "user@example.com", "password": "%s"}
                """.formatted(password))
                .andExpect(status().isOk());
    }

    @Test
    void login_blankFields_returns400WithBothFieldErrors() throws Exception {
        expectValidationError(postJson("/auth/login", """
                {"email": " ", "password": " "}
                """), "/auth/login")
                .andExpect(jsonPath("$.details[*].field", hasItems("email", "password")));

        verifyNoInteractions(authService);
    }

    @Test
    void login_malformedJson_returns400InvalidRequestBody() throws Exception {
        expectError(postJson("/auth/login", "not json"), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/auth/login");
    }

    // refresh

    @Test
    void refresh_validToken_returns200WithRotatedTokens() throws Exception {
        when(authService.refresh("old-refresh")).thenReturn(TOKENS);

        postJson("/auth/refresh", REFRESH_JSON)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"))
                .andExpect(jsonPath("$.expiresIn").value(900));
    }

    @Test
    void refresh_expiredToken_returns401RefreshTokenInvalid() throws Exception {
        when(authService.refresh("old-refresh")).thenThrow(new RefreshTokenExpiredException());

        expectError(postJson("/auth/refresh", REFRESH_JSON), 401, "REFRESH_TOKEN_INVALID",
                "The refresh token is invalid", "/auth/refresh");
    }

    @Test
    void refresh_unknownToken_returns401RefreshTokenInvalid() throws Exception {
        when(authService.refresh("old-refresh")).thenThrow(new RefreshTokenNotFoundException());

        expectError(postJson("/auth/refresh", REFRESH_JSON), 401, "REFRESH_TOKEN_INVALID",
                "The refresh token is invalid", "/auth/refresh");
    }

    @Test
    void refresh_revokedToken_returns401RefreshTokenInvalid() throws Exception {
        when(authService.refresh("old-refresh")).thenThrow(new RefreshTokenRevokedException());

        expectError(postJson("/auth/refresh", REFRESH_JSON), 401, "REFRESH_TOKEN_INVALID",
                "The refresh token is invalid", "/auth/refresh");
    }

    @Test
    void refresh_blankToken_returns400WithRefreshTokenFieldError() throws Exception {
        expectValidationError(postJson("/auth/refresh", """
                {"refreshToken": ""}
                """), "/auth/refresh")
                .andExpect(jsonPath("$.details[*].field", hasItem("refreshToken")));

        verifyNoInteractions(authService);
    }

    @Test
    void refresh_malformedJson_returns400InvalidRequestBody() throws Exception {
        expectError(postJson("/auth/refresh", "{"), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/auth/refresh");
    }

    // logout

    @Test
    void logout_validToken_returns204AndRevokesToken() throws Exception {
        postJson("/auth/logout", REFRESH_JSON)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(authService).logout("old-refresh");
    }

    @Test
    void logout_revokedToken_returns401RefreshTokenInvalid() throws Exception {
        doThrow(new RefreshTokenRevokedException()).when(authService).logout(anyString());

        expectError(postJson("/auth/logout", REFRESH_JSON), 401, "REFRESH_TOKEN_INVALID",
                "The refresh token is invalid", "/auth/logout");
    }

    @Test
    void logout_missingToken_returns400WithRefreshTokenFieldError() throws Exception {
        expectValidationError(postJson("/auth/logout", "{}"), "/auth/logout")
                .andExpect(jsonPath("$.details[*].field", hasItem("refreshToken")));

        verifyNoInteractions(authService);
    }

    @Test
    void logout_malformedJson_returns400InvalidRequestBody() throws Exception {
        expectError(postJson("/auth/logout", "[}"), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/auth/logout");
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions expectValidationError(ResultActions result, String path) throws Exception {
        return expectError(result, 400, "VALIDATION_ERROR", "Validation failed for the request", path);
    }

    private ResultActions expectError(ResultActions result, int status, String code, String message,
                                      String path) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
