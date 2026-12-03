package com.joblens.authentication.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.authentication.domain.exception.InvalidCurrentPasswordException;
import com.joblens.authentication.domain.exception.NewPasswordSameAsCurrentException;
import com.joblens.authentication.domain.exception.UserNotFoundException;
import com.joblens.authentication.domain.service.UserService;
import com.joblens.authentication.web.dto.response.UserResponse;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.ApiErrorAssertions.expectValidationError;
import static com.joblens.support.TestAuth.ACCESS_TOKEN;
import static com.joblens.support.TestAuth.AUTHENTICATED_USER;
import static com.joblens.support.TestAuth.authenticated;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@ImportWebSecurity
class UserControllerTest {

    private static final UUID PUBLIC_ID = AUTHENTICATED_USER.publicId();
    private static final String EMAIL = "user@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String NEW_PASSWORD = "new-secret-password";
    private static final String CHANGE_PASSWORD_JSON = """
            {"currentPassword": "secret-password", "newPassword": "new-secret-password"}
            """;
    private static final String DELETE_ACCOUNT_JSON = """
            {"password": "secret-password"}
            """;
    // 2 bytes per char in UTF-8, so these stay under the old 72-char limit
    private static final String PASSWORD_OF_72_BYTES = "é".repeat(36);
    private static final String PASSWORD_OF_73_BYTES = PASSWORD_OF_72_BYTES + "a";
    private static final UserResponse USER_RESPONSE = new UserResponse(PUBLIC_ID, EMAIL,
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-02-20T12:30:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @BeforeEach
    void setUp() {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
    }

    // getAccount

    @Test
    void getAccount_authenticated_returns200WithUser() throws Exception {
        when(userService.getAccount(AUTHENTICATED_USER)).thenReturn(USER_RESPONSE);

        mockMvc.perform(authenticated(get("/api/v1/users/me")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-02-20T12:30:00Z"))
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void getAccount_userNotFound_returns404UserNotFound() throws Exception {
        when(userService.getAccount(AUTHENTICATED_USER)).thenThrow(new UserNotFoundException());

        expectError(mockMvc.perform(authenticated(get("/api/v1/users/me"))), 404, "USER_NOT_FOUND",
                "User not found", "/api/v1/users/me");
    }

    @Test
    void getAccount_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/v1/users/me")), "/api/v1/users/me");

        verifyNoInteractions(userService);
    }

    @Test
    void getAccount_invalidToken_returns401AccessTokenInvalid() throws Exception {
        when(accessTokenAuthenticator.authenticate("invalid-token")).thenReturn(Optional.empty());

        expectUnauthorized(mockMvc.perform(get("/api/v1/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")), "/api/v1/users/me");

        verifyNoInteractions(userService);
    }

    @Test
    void getAccount_nonBearerAuthorizationHeader_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/v1/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz")), "/api/v1/users/me");

        verifyNoInteractions(userService);
    }

    // changePassword

    @Test
    void changePassword_validRequest_returns204AndChangesPassword() throws Exception {
        putJson("/api/v1/users/me/password", CHANGE_PASSWORD_JSON)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(userService).changePassword(AUTHENTICATED_USER, PASSWORD, NEW_PASSWORD);
    }

    @Test
    void changePassword_wrongCurrentPassword_returns400InvalidCurrentPassword() throws Exception {
        doThrow(new InvalidCurrentPasswordException()).when(userService)
                .changePassword(AUTHENTICATED_USER, PASSWORD, NEW_PASSWORD);

        expectError(putJson("/api/v1/users/me/password", CHANGE_PASSWORD_JSON), 400, "INVALID_CURRENT_PASSWORD",
                "The current password is incorrect", "/api/v1/users/me/password");
    }

    @Test
    void changePassword_newPasswordSameAsCurrent_returns400NewPasswordSameAsCurrent() throws Exception {
        doThrow(new NewPasswordSameAsCurrentException()).when(userService)
                .changePassword(AUTHENTICATED_USER, PASSWORD, PASSWORD);

        expectError(putJson("/api/v1/users/me/password", """
                {"currentPassword": "secret-password", "newPassword": "secret-password"}
                """), 400, "NEW_PASSWORD_SAME_AS_CURRENT",
                "The new password must be different from the current one", "/api/v1/users/me/password");
    }

    @Test
    void changePassword_userNotFound_returns404UserNotFound() throws Exception {
        doThrow(new UserNotFoundException()).when(userService)
                .changePassword(AUTHENTICATED_USER, PASSWORD, NEW_PASSWORD);

        expectError(putJson("/api/v1/users/me/password", CHANGE_PASSWORD_JSON), 404, "USER_NOT_FOUND",
                "User not found", "/api/v1/users/me/password");
    }

    @Test
    void changePassword_newPasswordShorterThan8_returns400WithNewPasswordFieldError() throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", """
                {"currentPassword": "secret-password", "newPassword": "1234567"}
                """), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItem("newPassword")));

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_newPasswordShorterThan8_returns400WithAtLeastMessage() throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", """
                {"currentPassword": "secret-password", "newPassword": "1234567"}
                """), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItem("newPassword")))
                .andExpect(jsonPath("$.details[*].message", hasItem("size must be at least 8")));

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_newPasswordLongerThan72_returns400WithNewPasswordFieldError() throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", """
                {"currentPassword": "secret-password", "newPassword": "%s"}
                """.formatted("a".repeat(73))), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItem("newPassword")));

        verifyNoInteractions(userService);
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 72})
    void changePassword_newPasswordAtLengthBoundary_returns204(int length) throws Exception {
        String newPassword = "a".repeat(length);

        putJson("/api/v1/users/me/password", """
                {"currentPassword": "secret-password", "newPassword": "%s"}
                """.formatted(newPassword))
                .andExpect(status().isNoContent());

        verify(userService).changePassword(AUTHENTICATED_USER, PASSWORD, newPassword);
    }

    @Test
    void changePassword_newPasswordOver72BytesWithMultibyteChars_returns400WithNewPasswordFieldError()
            throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", """
                {"currentPassword": "secret-password", "newPassword": "%s"}
                """.formatted(PASSWORD_OF_73_BYTES)), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItem("newPassword")));

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_newPasswordOf72BytesWithMultibyteChars_returns204() throws Exception {
        putJson("/api/v1/users/me/password", """
                {"currentPassword": "secret-password", "newPassword": "%s"}
                """.formatted(PASSWORD_OF_72_BYTES))
                .andExpect(status().isNoContent());

        verify(userService).changePassword(AUTHENTICATED_USER, PASSWORD, PASSWORD_OF_72_BYTES);
    }

    @Test
    void changePassword_shortCurrentPassword_doesNotApplyMinSizeConstraint() throws Exception {
        putJson("/api/v1/users/me/password", """
                {"currentPassword": "short", "newPassword": "new-secret-password"}
                """)
                .andExpect(status().isNoContent());

        verify(userService).changePassword(AUTHENTICATED_USER, "short", NEW_PASSWORD);
    }

    @Test
    void changePassword_currentPasswordLongerThan72_returns400WithCurrentPasswordFieldError() throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", """
                {"currentPassword": "%s", "newPassword": "new-secret-password"}
                """.formatted("a".repeat(73))), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItem("currentPassword")));

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_currentPasswordOver72BytesWithMultibyteChars_returns400WithCurrentPasswordFieldError()
            throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", """
                {"currentPassword": "%s", "newPassword": "new-secret-password"}
                """.formatted(PASSWORD_OF_73_BYTES)), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItem("currentPassword")));

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_currentPasswordOf72BytesWithMultibyteChars_returns204() throws Exception {
        putJson("/api/v1/users/me/password", """
                {"currentPassword": "%s", "newPassword": "new-secret-password"}
                """.formatted(PASSWORD_OF_72_BYTES))
                .andExpect(status().isNoContent());

        verify(userService).changePassword(AUTHENTICATED_USER, PASSWORD_OF_72_BYTES, NEW_PASSWORD);
    }

    @Test
    void changePassword_blankFields_returns400WithBothFieldErrors() throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", """
                {"currentPassword": " ", "newPassword": " "}
                """), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItems("currentPassword", "newPassword")));

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_missingFields_returns400WithBothFieldErrors() throws Exception {
        expectValidationError(putJson("/api/v1/users/me/password", "{}"), "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details[*].field", hasItems("currentPassword", "newPassword")));

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_malformedJson_returns400InvalidRequestBody() throws Exception {
        expectError(putJson("/api/v1/users/me/password", "{\"currentPassword\": "), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/api/v1/users/me/password")
                .andExpect(jsonPath("$.details").doesNotExist());

        verifyNoInteractions(userService);
    }

    @Test
    void changePassword_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(put("/api/v1/users/me/password")
                .contentType(MediaType.APPLICATION_JSON).content(CHANGE_PASSWORD_JSON)), "/api/v1/users/me/password");

        verifyNoInteractions(userService);
    }

    // deleteAccount

    @Test
    void deleteAccount_validRequest_returns204AndDeletesAccount() throws Exception {
        deleteJson("/api/v1/users/me", DELETE_ACCOUNT_JSON)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(userService).deleteAccount(AUTHENTICATED_USER, PASSWORD);
    }

    @Test
    void deleteAccount_wrongPassword_returns400InvalidCurrentPassword() throws Exception {
        doThrow(new InvalidCurrentPasswordException()).when(userService)
                .deleteAccount(AUTHENTICATED_USER, PASSWORD);

        expectError(deleteJson("/api/v1/users/me", DELETE_ACCOUNT_JSON), 400, "INVALID_CURRENT_PASSWORD",
                "The current password is incorrect", "/api/v1/users/me");
    }

    @Test
    void deleteAccount_userNotFound_returns404UserNotFound() throws Exception {
        doThrow(new UserNotFoundException()).when(userService).deleteAccount(AUTHENTICATED_USER, PASSWORD);

        expectError(deleteJson("/api/v1/users/me", DELETE_ACCOUNT_JSON), 404, "USER_NOT_FOUND",
                "User not found", "/api/v1/users/me");
    }

    @Test
    void deleteAccount_blankPassword_returns400WithPasswordFieldError() throws Exception {
        expectValidationError(deleteJson("/api/v1/users/me", """
                {"password": ""}
                """), "/api/v1/users/me")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        verifyNoInteractions(userService);
    }

    @Test
    void deleteAccount_missingPassword_returns400WithPasswordFieldError() throws Exception {
        expectValidationError(deleteJson("/api/v1/users/me", "{}"), "/api/v1/users/me")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        verifyNoInteractions(userService);
    }

    @Test
    void deleteAccount_passwordLongerThan72_returns400WithPasswordFieldError() throws Exception {
        expectValidationError(deleteJson("/api/v1/users/me", """
                {"password": "%s"}
                """.formatted("a".repeat(73))), "/api/v1/users/me")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        verifyNoInteractions(userService);
    }

    @Test
    void deleteAccount_passwordOver72BytesWithMultibyteChars_returns400WithPasswordFieldError() throws Exception {
        expectValidationError(deleteJson("/api/v1/users/me", """
                {"password": "%s"}
                """.formatted(PASSWORD_OF_73_BYTES)), "/api/v1/users/me")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        verifyNoInteractions(userService);
    }

    @Test
    void deleteAccount_passwordOf72BytesWithMultibyteChars_returns204() throws Exception {
        deleteJson("/api/v1/users/me", """
                {"password": "%s"}
                """.formatted(PASSWORD_OF_72_BYTES))
                .andExpect(status().isNoContent());

        verify(userService).deleteAccount(AUTHENTICATED_USER, PASSWORD_OF_72_BYTES);
    }

    @Test
    void deleteAccount_malformedJson_returns400InvalidRequestBody() throws Exception {
        expectError(deleteJson("/api/v1/users/me", "not json"), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/api/v1/users/me");

        verifyNoInteractions(userService);
    }

    @Test
    void deleteAccount_emptyBody_returns400InvalidRequestBody() throws Exception {
        expectError(deleteJson("/api/v1/users/me", ""), 400, "INVALID_REQUEST_BODY",
                "Malformed JSON in request body", "/api/v1/users/me");

        verifyNoInteractions(userService);
    }

    @Test
    void deleteAccount_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(delete("/api/v1/users/me")
                .contentType(MediaType.APPLICATION_JSON).content(DELETE_ACCOUNT_JSON)), "/api/v1/users/me");

        verifyNoInteractions(userService);
    }

    private ResultActions putJson(String path, String body) throws Exception {
        return mockMvc.perform(authenticated(put(path)).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions deleteJson(String path, String body) throws Exception {
        return mockMvc.perform(authenticated(delete(path)).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
