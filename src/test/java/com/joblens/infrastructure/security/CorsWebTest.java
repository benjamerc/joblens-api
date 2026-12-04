package com.joblens.infrastructure.security;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.authentication.domain.exception.InvalidCredentialsException;
import com.joblens.authentication.domain.service.AuthService;
import com.joblens.authentication.web.controller.AuthController;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The origins are set here, so neither CORS_ALLOWED_ORIGINS nor .env can change the result.
@WebMvcTest(controllers = AuthController.class, properties = "app.cors.allowed-origins=https://allowed.example")
@ImportWebSecurity
class CorsWebTest {

    private static final String ALLOWED_ORIGIN = "https://allowed.example";
    private static final String PROTECTED_PATH = "/api/v1/search-processes";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @Test
    void preflight_allowedOriginWithoutToken_returns200WithCorsHeaders() throws Exception {
        mockMvc.perform(options(PROTECTED_PATH)
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,POST,PUT,DELETE,OPTIONS"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "Authorization"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "3600"));
    }

    @Test
    void preflight_notAllowedOrigin_returns403() throws Exception {
        mockMvc.perform(options(PROTECTED_PATH)
                        .header(HttpHeaders.ORIGIN, "https://other.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void login_allowedOriginWithWrongPassword_returns401WithAllowOriginAndExposedHeaders() throws Exception {
        when(authService.login("user@example.com", "wrong-password")).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "user@example.com", "password": "wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        containsString("Content-Disposition")));
    }

    @Test
    void protectedEndpoint_allowedOriginWithoutToken_returns401WithAllowOrigin() throws Exception {
        mockMvc.perform(get(PROTECTED_PATH).header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN));
    }
}
