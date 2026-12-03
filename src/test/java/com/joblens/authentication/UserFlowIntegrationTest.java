package com.joblens.authentication;

import com.jayway.jsonpath.JsonPath;
import com.joblens.authentication.domain.entity.RefreshToken;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.repository.RefreshTokenRepository;
import com.joblens.authentication.domain.repository.UserRepository;
import com.joblens.authentication.infrastructure.security.JwtProperties;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.AuthFlowRequests.bearer;
import static com.joblens.support.AuthFlowRequests.deleteAccount;
import static com.joblens.support.AuthFlowRequests.registerAndLogin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every request commits, so FK constraints and
 * persisted password changes are observed as they would be in production.
 */
@FlowIntegrationTest
class UserFlowIntegrationTest {

    private static final String EMAIL = "user-flow@example.com";
    private static final String OTHER_EMAIL = "user-flow-other@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String NEW_PASSWORD = "new-secret-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @Autowired
    private JwtProperties jwtProperties;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    @Test
    void getAccount_validAccessToken_returnsUser() throws Exception {
        MvcResult loginResult = registerAndLogin(mockMvc, EMAIL, PASSWORD);
        User user = userRepository.findByEmail(EMAIL).orElseThrow();

        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicId").value(user.getPublicId().toString()))
                .andExpect(jsonPath("$.email").value(EMAIL));
    }

    @Test
    void getAccount_tamperedAccessToken_returns401AccessTokenInvalid() throws Exception {
        String bearer = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        int signatureStart = bearer.lastIndexOf('.') + 1;
        char replacement = bearer.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String tampered = bearer.substring(0, signatureStart) + replacement + bearer.substring(signatureStart + 1);

        expectUnauthorized(mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, tampered)), "/api/v1/users/me");
    }

    @Test
    void getAccount_accessTokenWithoutSubject_returns401AccessTokenInvalid() throws Exception {
        String token = Jwts.builder()
                .issuer(jwtProperties.issuer())
                .expiration(Date.from(Instant.now().plus(jwtProperties.accessTokenTtl())))
                .signWith(signingKey())
                .compact();

        expectUnauthorized(mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)),
                "/api/v1/users/me");
    }

    // Real user, valid signature, issuer and subject: only the missing exp can cause the 401.
    @Test
    void getAccount_accessTokenWithoutExpiration_returns401AccessTokenInvalid() throws Exception {
        registerAndLogin(mockMvc, EMAIL, PASSWORD);
        User user = userRepository.findByEmail(EMAIL).orElseThrow();
        String token = Jwts.builder()
                .issuer(jwtProperties.issuer())
                .subject(user.getPublicId().toString())
                .signWith(signingKey())
                .compact();

        expectUnauthorized(mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)),
                "/api/v1/users/me");
    }

    @Test
    void getAccount_accessTokenAfterAccountDeletion_returns401AccessTokenInvalid() throws Exception {
        String bearer = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        deleteAccount(mockMvc, bearer, PASSWORD).andExpect(status().isNoContent());

        expectUnauthorized(mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer)), "/api/v1/users/me");
    }

    @Test
    void unknownPath_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/no-such-path")), "/no-such-path");
    }

    @Test
    void changePassword_validRequest_revokesSessionsAndUpdatesCredentials() throws Exception {
        MvcResult loginResult = registerAndLogin(mockMvc, EMAIL, PASSWORD);
        String refreshToken = refreshTokenFrom(loginResult);

        mockMvc.perform(put("/api/v1/users/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer(loginResult))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "%s", "newPassword": "%s"}
                                """.formatted(PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isNoContent());

        assertThat(refreshTokenRepository.findAll()).hasSize(1).allMatch(RefreshToken::isRevoked);
        refresh(refreshToken).andExpect(status().isUnauthorized());
        login(PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void deleteAccount_userWithRefreshTokens_deletesUserAndTokens() throws Exception {
        MvcResult loginResult = registerAndLogin(mockMvc, EMAIL, PASSWORD);
        refresh(refreshTokenFrom(loginResult)).andExpect(status().isOk());
        login(PASSWORD).andExpect(status().isOk());
        registerAndLogin(mockMvc, OTHER_EMAIL, PASSWORD);
        assertThat(refreshTokenRepository.findAll()).hasSize(4);

        deleteAccount(mockMvc, bearer(loginResult), PASSWORD).andExpect(status().isNoContent());

        assertThat(userRepository.findAll()).extracting(User::getEmail).containsExactly(OTHER_EMAIL);
        assertThat(refreshTokenRepository.findAll()).hasSize(1);
        login(PASSWORD).andExpect(status().isUnauthorized());
    }

    private ResultActions login(String password) throws Exception {
        return postJson("/api/v1/auth/login", credentialsBody(password));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return postJson("/api/v1/auth/refresh", """
                {"refreshToken": "%s"}
                """.formatted(refreshToken));
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String credentialsBody(String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(EMAIL, password);
    }

    private static String refreshTokenFrom(MvcResult loginResult) throws Exception {
        return JsonPath.read(loginResult.getResponse().getContentAsString(), "$.refreshToken");
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8));
    }
}
