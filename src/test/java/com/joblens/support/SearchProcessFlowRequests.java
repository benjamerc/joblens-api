package com.joblens.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real HTTP search process requests shared by the flow tests.
 */
public final class SearchProcessFlowRequests {

    private SearchProcessFlowRequests() {
    }

    public static UUID createSearchProcess(MockMvc mockMvc, String bearer, String name) throws Exception {
        String publicId = JsonPath.read(postSearchProcess(mockMvc, bearer, name)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.publicId");
        return UUID.fromString(publicId);
    }

    public static ResultActions postSearchProcess(MockMvc mockMvc, String bearer, String name) throws Exception {
        return mockMvc.perform(post("/api/v1/search-processes")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "%s"}
                        """.formatted(name)));
    }

    public static ResultActions assignConfiguration(MockMvc mockMvc, String bearer, UUID searchProcessPublicId,
                                                    UUID configurationPublicId) throws Exception {
        return mockMvc.perform(put("/api/v1/search-processes/{publicId}/configuration/{configurationPublicId}",
                searchProcessPublicId, configurationPublicId)
                .header(HttpHeaders.AUTHORIZATION, bearer));
    }
}
