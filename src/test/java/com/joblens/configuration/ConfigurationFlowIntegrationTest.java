package com.joblens.configuration;

import com.jayway.jsonpath.JsonPath;
import com.joblens.support.DatabaseCleaner;
import com.joblens.support.FlowIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.AuthFlowRequests.bearer;
import static com.joblens.support.AuthFlowRequests.registerAndLogin;
import static com.joblens.support.SearchProcessFlowRequests.assignConfiguration;
import static com.joblens.support.SearchProcessFlowRequests.createSearchProcess;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Not @Transactional on purpose: every request commits, so the rows are read back as they were
 * persisted and the foreign keys between search_process and configuration apply as in production.
 */
@FlowIntegrationTest
class ConfigurationFlowIntegrationTest {

    private static final String EMAIL = "configuration-flow@example.com";
    private static final String OTHER_EMAIL = "configuration-flow-other@example.com";
    private static final String PASSWORD = "secret-password";
    private static final String CONFIGURATION_JSON = """
            {"name": "Java roles", "jobPosition": "Backend developer"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DatabaseCleaner databaseCleaner;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    @Test
    void create_ownProcess_returns201AndPersistsNormalizedRowLinkedToProcess() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        createSearchProcess(mockMvc, token, "Backend jobs");
        String processPublicId = createSearchProcess(mockMvc, token, "Backend jobs").toString();

        MvcResult result = postConfiguration(token, processPublicId, """
                {"name": "  Java roles  ", "jobPosition": "  Backend developer  ", "description": "   ",
                 "workMode": "REMOTE"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Java roles"))
                .andExpect(jsonPath("$.jobPosition").value("Backend developer"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.workMode").value("REMOTE"))
                .andReturn();
        String publicId = publicIdFrom(result);
        String createdAt = JsonPath.read(result.getResponse().getContentAsString(), "$.createdAt");

        assertThat(jdbcTemplate.queryForObject(
                "select created_at from configuration where public_id = ?::uuid", OffsetDateTime.class, publicId)
                .toInstant()).isEqualTo(Instant.parse(createdAt));
        assertThat(jdbcTemplate.queryForObject(
                "select name from configuration where public_id = ?::uuid", String.class, publicId))
                .isEqualTo("Java roles");
        assertThat(jdbcTemplate.queryForObject(
                "select job_position from configuration where public_id = ?::uuid", String.class, publicId))
                .isEqualTo("Backend developer");
        assertThat(jdbcTemplate.queryForObject(
                "select description from configuration where public_id = ?::uuid", String.class, publicId))
                .isNull();
        assertThat(jdbcTemplate.queryForObject(
                "select work_mode from configuration where public_id = ?::uuid", String.class, publicId))
                .isEqualTo("REMOTE");
        assertThat(jdbcTemplate.queryForObject("""
                select sp.public_id::text from configuration c
                join search_process sp on sp.id = c.search_process_id
                where c.public_id = ?::uuid""", String.class, publicId))
                .isEqualTo(processPublicId);
    }

    @Test
    void create_otherUsersProcess_returns404SearchProcessNotFoundAndStoresNothing() throws Exception {
        String processPublicId = createSearchProcess(mockMvc, bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD)),
                "Backend jobs").toString();
        String otherToken = bearer(registerAndLogin(mockMvc, OTHER_EMAIL, PASSWORD));

        expectError(postConfiguration(otherToken, processPublicId, CONFIGURATION_JSON), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found",
                "/api/v1/search-processes/" + processPublicId + "/configurations");

        assertThat(countConfigurations()).isZero();
    }

    @Test
    void assignConfiguration_secondConfiguration_pointsProcessToItAndKeepsFirstAsHistory() throws Exception {
        String token = bearer(registerAndLogin(mockMvc, EMAIL, PASSWORD));
        String processPublicId = createSearchProcess(mockMvc, token, "Backend jobs").toString();
        String first = publicIdFrom(postConfiguration(token, processPublicId, CONFIGURATION_JSON).andReturn());
        String second = publicIdFrom(postConfiguration(token, processPublicId, CONFIGURATION_JSON).andReturn());

        assignConfiguration(mockMvc, token, UUID.fromString(processPublicId), UUID.fromString(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(first));
        assignConfiguration(mockMvc, token, UUID.fromString(processPublicId), UUID.fromString(second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(second));

        mockMvc.perform(get("/api/v1/search-processes/{publicId}", processPublicId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(second));
        assertThat(countConfigurations()).isEqualTo(2);
    }


    private ResultActions postConfiguration(String token, String processPublicId, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/search-processes/{searchProcessPublicId}/configurations", processPublicId)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private long countConfigurations() {
        return jdbcTemplate.queryForObject("select count(*) from configuration", Long.class);
    }

    private static String publicIdFrom(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.publicId");
    }
}
