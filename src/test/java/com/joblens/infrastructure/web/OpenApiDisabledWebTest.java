package com.joblens.infrastructure.web;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.TestAuth.ACCESS_TOKEN;
import static com.joblens.support.TestAuth.AUTHENTICATED_USER;
import static com.joblens.support.TestAuth.authenticated;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The property is set here, so neither OPENAPI_ENABLED nor .env can change the result.
@WebMvcTest(controllers = OpenApiController.class, properties = "app.openapi.enabled=false")
@ImportWebSecurity
class OpenApiDisabledWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @Test
    void getSpec_withoutToken_returns401() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/openapi.yaml")), "/openapi.yaml");
    }

    @Test
    void getUiPage_withoutToken_returns401() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/swagger-ui")), "/swagger-ui");
    }

    @Test
    void getWebjarAsset_withoutToken_returns401() throws Exception {
        String path = "/webjars/swagger-ui/" + OpenApiController.swaggerUiVersion() + "/swagger-ui-bundle.js";

        expectUnauthorized(mockMvc.perform(get(path)), path);
    }

    @Test
    void getSpec_withToken_returns404() throws Exception {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));

        mockMvc.perform(authenticated(get("/openapi.yaml"))).andExpect(status().isNotFound());
    }

    @Test
    void getUiPage_withToken_returns404() throws Exception {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));

        mockMvc.perform(authenticated(get("/swagger-ui"))).andExpect(status().isNotFound());
    }

    @Test
    void getWebjarAsset_withToken_returns403() throws Exception {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
        String path = "/webjars/swagger-ui/" + OpenApiController.swaggerUiVersion() + "/swagger-ui-bundle.js";

        expectError(mockMvc.perform(authenticated(get(path))), 403, "ACCESS_DENIED", "Access denied", path);
    }

    @Test
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/v1/search-processes")), "/api/v1/search-processes");
    }
}
