package com.joblens.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real HTTP auth requests shared by the flow tests.
 */
public final class AuthFlowRequests {

    private AuthFlowRequests() {
    }

    public static MvcResult registerAndLogin(MockMvc mockMvc, String email, String password) throws Exception {
        postJson(mockMvc, "/api/v1/auth/register", credentialsBody(email, password)).andExpect(status().isCreated());
        return postJson(mockMvc, "/api/v1/auth/login", credentialsBody(email, password))
                .andExpect(status().isOk())
                .andReturn();
    }

    public static ResultActions deleteAccount(MockMvc mockMvc, String bearer, String password) throws Exception {
        return mockMvc.perform(delete("/api/v1/users/me")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"password": "%s"}
                        """.formatted(password)));
    }

    public static String bearer(MvcResult loginResult) throws Exception {
        return "Bearer " + JsonPath.read(loginResult.getResponse().getContentAsString(), "$.accessToken");
    }

    private static ResultActions postJson(MockMvc mockMvc, String path, String body) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String credentialsBody(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }
}
