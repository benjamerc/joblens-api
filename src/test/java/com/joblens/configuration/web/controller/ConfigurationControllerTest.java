package com.joblens.configuration.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.configuration.domain.entity.WorkMode;
import com.joblens.configuration.domain.exception.ConfigurationNotFoundException;
import com.joblens.configuration.domain.exception.SearchProcessForConfigurationNotFoundException;
import com.joblens.configuration.domain.service.ConfigurationService;
import com.joblens.configuration.web.dto.response.ConfigurationResponse;
import com.joblens.support.ApiErrorAssertions;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.TestAuth.ACCESS_TOKEN;
import static com.joblens.support.TestAuth.AUTHENTICATED_USER;
import static com.joblens.support.TestAuth.authenticated;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ConfigurationController.class)
@ImportWebSecurity
class ConfigurationControllerTest {

    private static final UUID SEARCH_PROCESS_ID = UUID.fromString("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
    private static final UUID CONFIGURATION_ID = UUID.fromString("7e6d5c4b-3a2f-4e1d-9c8b-7a6f5e4d3c2b");
    private static final String CONFIGURATIONS_PATH = "/api/v1/search-processes/" + SEARCH_PROCESS_ID + "/configurations";
    private static final String CONFIGURATION_PATH = CONFIGURATIONS_PATH + "/" + CONFIGURATION_ID;
    private static final String NAME = "Java Madrid";
    private static final String DESCRIPTION = "Senior backend roles";
    private static final String JOB_POSITION = "Backend developer";
    private static final String EXCLUDED_KEYWORDS = "PHP, consultancy";
    private static final String TECHNOLOGIES = "Java, Spring Boot, PostgreSQL";
    private static final String EXPERIENCE = "3-5 years";
    private static final String LOCATION = "Madrid";
    private static final String CREATE_JSON = """
            {"name": "Java Madrid", "description": "Senior backend roles", "jobPosition": "Backend developer",
             "excludedKeywords": "PHP, consultancy", "technologies": "Java, Spring Boot, PostgreSQL",
             "experience": "3-5 years", "location": "Madrid", "workMode": "REMOTE"}
            """;
    private static final ConfigurationResponse CONFIGURATION_RESPONSE = new ConfigurationResponse(
            CONFIGURATION_ID, NAME, DESCRIPTION, JOB_POSITION, EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE,
            LOCATION, WorkMode.REMOTE, Instant.parse("2026-01-15T10:00:00Z"));
    private static final String CONFIGURATION_JSON = """
            {"publicId": "7e6d5c4b-3a2f-4e1d-9c8b-7a6f5e4d3c2b", "name": "Java Madrid",
             "description": "Senior backend roles", "jobPosition": "Backend developer",
             "excludedKeywords": "PHP, consultancy", "technologies": "Java, Spring Boot, PostgreSQL",
             "experience": "3-5 years", "location": "Madrid", "workMode": "REMOTE",
             "createdAt": "2026-01-15T10:00:00Z"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConfigurationService configurationService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @BeforeEach
    void setUp() {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
    }

    // create

    @Test
    void create_validRequest_returns201WithConfigurationAndPassesUserPublicIdAndValues() throws Exception {
        when(configurationService.create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, DESCRIPTION, JOB_POSITION,
                EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE))
                .thenReturn(CONFIGURATION_RESPONSE);

        postJson(CREATE_JSON)
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(CONFIGURATION_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.jobPosition").value(JOB_POSITION))
                .andExpect(jsonPath("$.excludedKeywords").value(EXCLUDED_KEYWORDS))
                .andExpect(jsonPath("$.technologies").value(TECHNOLOGIES))
                .andExpect(jsonPath("$.experience").value(EXPERIENCE))
                .andExpect(jsonPath("$.location").value(LOCATION))
                .andExpect(jsonPath("$.workMode").value("REMOTE"))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.searchProcessId").doesNotExist());
    }

    @Test
    void create_onlyRequiredFields_returns201AndPassesNullOptionalFields() throws Exception {
        postJson("""
                {"name": "Java Madrid", "jobPosition": "Backend developer"}
                """)
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, null, JOB_POSITION,
                null, null, null, null, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"name": " ", "jobPosition": "Backend developer"}
            """,
            """
            {"jobPosition": "Backend developer"}
            """})
    void create_blankOrMissingName_returns400WithNameFieldError(String body) throws Exception {
        expectValidationError(postJson(body))
                .andExpect(jsonPath("$.details[*].field", hasItem("name")));

        verifyNoInteractions(configurationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"name": "Java Madrid", "jobPosition": " "}
            """,
            """
            {"name": "Java Madrid"}
            """})
    void create_blankOrMissingJobPosition_returns400WithJobPositionFieldError(String body) throws Exception {
        expectValidationError(postJson(body))
                .andExpect(jsonPath("$.details[*].field", hasItem("jobPosition")));

        verifyNoInteractions(configurationService);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            name             | 256  | {"name": "%s", "jobPosition": "Backend developer"}
            jobPosition      | 256  | {"name": "Java Madrid", "jobPosition": "%s"}
            description      | 2001 | {"name": "Java Madrid", "jobPosition": "Backend developer", "description": "%s"}
            excludedKeywords | 2001 | {"name": "Java Madrid", "jobPosition": "Backend developer", "excludedKeywords": "%s"}
            technologies     | 2001 | {"name": "Java Madrid", "jobPosition": "Backend developer", "technologies": "%s"}
            experience       | 101  | {"name": "Java Madrid", "jobPosition": "Backend developer", "experience": "%s"}
            location         | 256  | {"name": "Java Madrid", "jobPosition": "Backend developer", "location": "%s"}
            """)
    void create_fieldLongerThanMaximum_returns400WithFieldError(String field, int length, String bodyTemplate)
            throws Exception {
        expectValidationError(postJson(bodyTemplate.formatted("a".repeat(length))))
                .andExpect(jsonPath("$.details[*].field", hasItem(field)));

        verifyNoInteractions(configurationService);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 255})
    void create_nameAtLengthBoundary_returns201(int length) throws Exception {
        String name = "a".repeat(length);

        postJson("""
                {"name": "%s", "jobPosition": "Backend developer"}
                """.formatted(name))
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, name, null, JOB_POSITION,
                null, null, null, null, null);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 255})
    void create_jobPositionAtLengthBoundary_returns201(int length) throws Exception {
        String jobPosition = "a".repeat(length);

        postJson("""
                {"name": "Java Madrid", "jobPosition": "%s"}
                """.formatted(jobPosition))
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, null, jobPosition,
                null, null, null, null, null);
    }

    @Test
    void create_descriptionAtLengthBoundary_returns201() throws Exception {
        String description = "a".repeat(2000);

        postJson("""
                {"name": "Java Madrid", "jobPosition": "Backend developer", "description": "%s"}
                """.formatted(description))
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, description, JOB_POSITION,
                null, null, null, null, null);
    }

    @Test
    void create_excludedKeywordsAtLengthBoundary_returns201() throws Exception {
        String excludedKeywords = "a".repeat(2000);

        postJson("""
                {"name": "Java Madrid", "jobPosition": "Backend developer", "excludedKeywords": "%s"}
                """.formatted(excludedKeywords))
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, null, JOB_POSITION,
                excludedKeywords, null, null, null, null);
    }

    @Test
    void create_technologiesAtLengthBoundary_returns201() throws Exception {
        String technologies = "a".repeat(2000);

        postJson("""
                {"name": "Java Madrid", "jobPosition": "Backend developer", "technologies": "%s"}
                """.formatted(technologies))
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, null, JOB_POSITION,
                null, technologies, null, null, null);
    }

    @Test
    void create_experienceAtLengthBoundary_returns201() throws Exception {
        String experience = "a".repeat(100);

        postJson("""
                {"name": "Java Madrid", "jobPosition": "Backend developer", "experience": "%s"}
                """.formatted(experience))
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, null, JOB_POSITION,
                null, null, experience, null, null);
    }

    @Test
    void create_locationAtLengthBoundary_returns201() throws Exception {
        String location = "a".repeat(255);

        postJson("""
                {"name": "Java Madrid", "jobPosition": "Backend developer", "location": "%s"}
                """.formatted(location))
                .andExpect(status().isCreated());

        verify(configurationService).create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, null, JOB_POSITION,
                null, null, null, location, null);
    }

    @Test
    void create_invalidWorkMode_returns400InvalidRequestBody() throws Exception {
        expectError(postJson("""
                {"name": "Java Madrid", "jobPosition": "Backend developer", "workMode": "FOO"}
                """), 400, "INVALID_REQUEST_BODY", "Malformed JSON in request body", CONFIGURATIONS_PATH);

        verifyNoInteractions(configurationService);
    }

    @Test
    void create_invalidSearchProcessPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/not-a-uuid/configurations";

        expectError(mockMvc.perform(authenticated(post(path))
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_JSON)), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(configurationService);
    }

    // Also covers another user's process: the service reports both cases with the same exception.
    @Test
    void create_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(configurationService.create(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, DESCRIPTION, JOB_POSITION,
                EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE))
                .thenThrow(new SearchProcessForConfigurationNotFoundException());

        expectError(postJson(CREATE_JSON), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", CONFIGURATIONS_PATH);
    }

    @Test
    void create_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(post(CONFIGURATIONS_PATH)
                .contentType(MediaType.APPLICATION_JSON).content(CREATE_JSON)), CONFIGURATIONS_PATH);

        verifyNoInteractions(configurationService);
    }

    // list

    @Test
    void list_severalConfigurations_returns200WithConfigurationsInServiceOrder() throws Exception {
        UUID otherId = UUID.fromString("1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e");
        when(configurationService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID)).thenReturn(List.of(
                CONFIGURATION_RESPONSE,
                new ConfigurationResponse(otherId, "React Madrid", null, "Frontend developer", null, null, null,
                        null, null, Instant.parse("2026-01-10T08:00:00Z"))));

        expectConfigurationJson(mockMvc.perform(authenticated(get(CONFIGURATIONS_PATH)))
                .andExpect(status().isOk()), """
                [{"publicId": "7e6d5c4b-3a2f-4e1d-9c8b-7a6f5e4d3c2b", "name": "Java Madrid",
                  "description": "Senior backend roles", "jobPosition": "Backend developer",
                  "excludedKeywords": "PHP, consultancy", "technologies": "Java, Spring Boot, PostgreSQL",
                  "experience": "3-5 years", "location": "Madrid", "workMode": "REMOTE",
                  "createdAt": "2026-01-15T10:00:00Z"},
                 {"publicId": "1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e", "name": "React Madrid",
                  "description": null, "jobPosition": "Frontend developer", "excludedKeywords": null,
                  "technologies": null, "experience": null, "location": null, "workMode": null,
                  "createdAt": "2026-01-10T08:00:00Z"}]
                """);
    }

    @Test
    void list_noConfigurations_returns200WithEmptyArray() throws Exception {
        when(configurationService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID)).thenReturn(List.of());

        mockMvc.perform(authenticated(get(CONFIGURATIONS_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void list_invalidSearchProcessPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/not-a-uuid/configurations";

        expectError(mockMvc.perform(authenticated(get(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(configurationService);
    }

    @Test
    void list_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(configurationService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID))
                .thenThrow(new SearchProcessForConfigurationNotFoundException());

        expectError(mockMvc.perform(authenticated(get(CONFIGURATIONS_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", CONFIGURATIONS_PATH);
    }

    @Test
    void list_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get(CONFIGURATIONS_PATH)), CONFIGURATIONS_PATH);

        verifyNoInteractions(configurationService);
    }

    // get

    @Test
    void get_ownProcessAndConfiguration_returns200WithConfigurationAndPassesUserAndPublicIds() throws Exception {
        when(configurationService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CONFIGURATION_ID))
                .thenReturn(CONFIGURATION_RESPONSE);

        expectConfigurationJson(mockMvc.perform(authenticated(get(CONFIGURATION_PATH)))
                .andExpect(status().isOk()), CONFIGURATION_JSON);
    }

    @Test
    void get_invalidSearchProcessPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/not-a-uuid/configurations/" + CONFIGURATION_ID;

        expectError(mockMvc.perform(authenticated(get(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(configurationService);
    }

    @Test
    void get_invalidConfigurationPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = CONFIGURATIONS_PATH + "/not-a-uuid";

        expectError(mockMvc.perform(authenticated(get(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(configurationService);
    }

    @Test
    void get_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(configurationService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CONFIGURATION_ID))
                .thenThrow(new SearchProcessForConfigurationNotFoundException());

        expectError(mockMvc.perform(authenticated(get(CONFIGURATION_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", CONFIGURATION_PATH);
    }

    // Also covers a configuration of another process: the service reports both cases with the same exception.
    @Test
    void get_configurationNotFound_returns404ConfigurationNotFound() throws Exception {
        when(configurationService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CONFIGURATION_ID))
                .thenThrow(new ConfigurationNotFoundException());

        expectError(mockMvc.perform(authenticated(get(CONFIGURATION_PATH))), 404,
                "CONFIGURATION_NOT_FOUND", "Configuration not found", CONFIGURATION_PATH);
    }

    @Test
    void get_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get(CONFIGURATION_PATH)), CONFIGURATION_PATH);

        verifyNoInteractions(configurationService);
    }

    private ResultActions postJson(String body) throws Exception {
        return mockMvc.perform(authenticated(post(CONFIGURATIONS_PATH))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions expectValidationError(ResultActions result) throws Exception {
        return ApiErrorAssertions.expectValidationError(result, CONFIGURATIONS_PATH);
    }

    private static void expectConfigurationJson(ResultActions result, String expectedJson) throws Exception {
        result
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json(expectedJson, JsonCompareMode.STRICT));
    }
}
