package com.joblens.authentication;

import com.jayway.jsonpath.JsonPath;
import com.joblens.authentication.domain.entity.RefreshToken;
import com.joblens.authentication.domain.repository.RefreshTokenRepository;
import com.joblens.authentication.domain.repository.UserRepository;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static com.joblens.support.ApiErrorAssertions.expectValidationError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every request commits, so rotate's noRollbackFor
 * and the bulk revocation are observed as they would be in production.
 */
@FlowIntegrationTest
class AuthFlowIntegrationTest {

    private static final String EMAIL = "flow@example.com";
    private static final String PASSWORD = "secret-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    @Test
    void register_mixedCaseEmail_persistsLowercaseEmail() throws Exception {
        register("Flow@Example.COM").andExpect(status().isCreated());

        assertThat(userRepository.existsByEmail(EMAIL)).isTrue();
    }

    @Test
    void register_existingEmail_returns409() throws Exception {
        register(EMAIL).andExpect(status().isCreated());

        register(EMAIL)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
    }

    @Test
    void register_passwordOver72BytesWithMultibyteChars_returns400AndCreatesNoUser() throws Exception {
        // 37 chars, 73 bytes: BCrypt would reject it with a 500 if validation let it through
        String password = "é".repeat(36) + "a";

        expectValidationError(postJson("/api/v1/auth/register", """
                {"email": "%s", "password": "%s"}
                """.formatted(EMAIL, password)), "/api/v1/auth/register")
                .andExpect(jsonPath("$.details[*].field", hasItem("password")));

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void login_registeredUser_returnsTokens() throws Exception {
        register(EMAIL).andExpect(status().isCreated());

        login()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresInSeconds").value(900));
    }

    @Test
    void refresh_validToken_rotatesAndRevokesOldToken() throws Exception {
        String oldToken = registerAndLogin();

        String newToken = refreshTokenFrom(refresh(oldToken).andExpect(status().isOk()));

        assertThat(newToken).isNotEqualTo(oldToken);
        assertThat(refreshTokenRepository.findAll())
                .hasSize(2)
                .filteredOn(RefreshToken::isRevoked)
                .hasSize(1);
        refresh(newToken).andExpect(status().isOk());
    }

    @Test
    void refresh_reusedOldToken_returns401AndRevokesAllSessions() throws Exception {
        String oldToken = registerAndLogin();
        String rotatedToken = refreshTokenFrom(refresh(oldToken).andExpect(status().isOk()));
        String otherSession = refreshTokenFrom(login().andExpect(status().isOk()));

        refresh(oldToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));

        assertThat(refreshTokenRepository.findAll())
                .hasSize(3)
                .allMatch(RefreshToken::isRevoked);
        refresh(rotatedToken).andExpect(status().isUnauthorized());
        refresh(otherSession).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_calledTwice_returns204AndRevokesToken() throws Exception {
        String token = registerAndLogin();

        logout(token).andExpect(status().isNoContent());
        logout(token).andExpect(status().isNoContent());

        assertThat(refreshTokenRepository.findAll()).singleElement()
                .extracting(RefreshToken::isRevoked)
                .isEqualTo(true);
        refresh(token).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_unknownToken_returns204() throws Exception {
        logout("never-issued-token").andExpect(status().isNoContent());
    }

    private String registerAndLogin() throws Exception {
        register(EMAIL).andExpect(status().isCreated());
        return refreshTokenFrom(login().andExpect(status().isOk()));
    }

    private ResultActions register(String email) throws Exception {
        return postJson("/api/v1/auth/register", """
                {"email": "%s", "password": "%s"}
                """.formatted(email, PASSWORD));
    }

    private ResultActions login() throws Exception {
        return postJson("/api/v1/auth/login", """
                {"email": "%s", "password": "%s"}
                """.formatted(EMAIL, PASSWORD));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return postJson("/api/v1/auth/refresh", refreshTokenBody(refreshToken));
    }

    private ResultActions logout(String refreshToken) throws Exception {
        return postJson("/api/v1/auth/logout", refreshTokenBody(refreshToken));
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String refreshTokenBody(String refreshToken) {
        return """
                {"refreshToken": "%s"}
                """.formatted(refreshToken);
    }

    private static String refreshTokenFrom(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.refreshToken");
    }
}
