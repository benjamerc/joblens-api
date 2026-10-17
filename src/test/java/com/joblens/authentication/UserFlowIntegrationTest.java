package com.joblens.authentication;

import com.jayway.jsonpath.JsonPath;
import com.joblens.authentication.domain.entity.RefreshToken;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.repository.RefreshTokenRepository;
import com.joblens.authentication.domain.repository.UserRepository;
import com.joblens.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every request commits, so FK constraints and
 * persisted password changes are observed as they would be in production.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class UserFlowIntegrationTest {

    private static final String EMAIL = "user-flow@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String NEW_PASSWORD = "new-secret-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void cleanDatabase() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void getAccount_validAccessToken_returnsUser() throws Exception {
        MvcResult loginResult = registerAndLogin();
        User user = userRepository.findByEmail(EMAIL).orElseThrow();

        mockMvc.perform(get("/users/me").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicId").value(user.getPublicId().toString()))
                .andExpect(jsonPath("$.email").value(EMAIL));
    }

    @Test
    void changePassword_validRequest_revokesSessionsAndUpdatesCredentials() throws Exception {
        MvcResult loginResult = registerAndLogin();
        String refreshToken = refreshTokenFrom(loginResult);

        mockMvc.perform(put("/users/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer(loginResult))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "%s", "newPassword": "%s"}
                                """.formatted(PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isNoContent());

        assertThat(refreshTokenRepository.findAll()).allMatch(RefreshToken::isRevoked);
        refresh(refreshToken).andExpect(status().isUnauthorized());
        login(PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void deleteAccount_userWithRefreshTokens_deletesUserAndTokens() throws Exception {
        MvcResult loginResult = registerAndLogin();
        refresh(refreshTokenFrom(loginResult)).andExpect(status().isOk());
        login(PASSWORD).andExpect(status().isOk());
        assertThat(refreshTokenRepository.findAll()).hasSize(3);

        mockMvc.perform(delete("/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(loginResult))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password": "%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isNoContent());

        assertThat(userRepository.findAll()).isEmpty();
        assertThat(refreshTokenRepository.findAll()).isEmpty();
        login(PASSWORD).andExpect(status().isUnauthorized());
    }

    private MvcResult registerAndLogin() throws Exception {
        postJson("/auth/register", credentialsBody(PASSWORD)).andExpect(status().isCreated());
        return login(PASSWORD).andExpect(status().isOk()).andReturn();
    }

    private ResultActions login(String password) throws Exception {
        return postJson("/auth/login", credentialsBody(password));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return postJson("/auth/refresh", """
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

    private static String bearer(MvcResult loginResult) throws Exception {
        return "Bearer " + JsonPath.read(loginResult.getResponse().getContentAsString(), "$.accessToken");
    }

    private static String refreshTokenFrom(MvcResult loginResult) throws Exception {
        return JsonPath.read(loginResult.getResponse().getContentAsString(), "$.refreshToken");
    }
}
