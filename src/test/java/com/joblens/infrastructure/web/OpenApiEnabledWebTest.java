package com.joblens.infrastructure.web;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The property is set here, so neither OPENAPI_ENABLED nor .env can change the result.
@WebMvcTest(controllers = OpenApiController.class, properties = "app.openapi.enabled=true")
@ImportWebSecurity
class OpenApiEnabledWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @Test
    void getSpec_withoutToken_returns200WithClasspathFile() throws Exception {
        byte[] file = new ClassPathResource("openapi/openapi.yaml").getContentAsByteArray();

        mockMvc.perform(get("/openapi.yaml"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/yaml;charset=UTF-8"))
                .andExpect(content().bytes(file));
    }

    @Test
    void getUiPage_withoutToken_returns200ReferencingSpecAndWebjar() throws Exception {
        String bundlePath = "/webjars/swagger-ui/" + OpenApiController.swaggerUiVersion() + "/swagger-ui-bundle.js";

        mockMvc.perform(get("/swagger-ui"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/html;charset=UTF-8"))
                .andExpect(content().string(containsString("url: \"/openapi.yaml\"")))
                .andExpect(content().string(containsString("src=\"" + bundlePath + "\"")));
    }

    @Test
    void getWebjarAsset_withoutToken_returns200() throws Exception {
        mockMvc.perform(get("/webjars/swagger-ui/" + OpenApiController.swaggerUiVersion() + "/swagger-ui-bundle.js"))
                .andExpect(status().isOk());
    }

    @Test
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/v1/search-processes")), "/api/v1/search-processes");
    }
}
