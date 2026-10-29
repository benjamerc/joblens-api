package com.joblens.searchprocess.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.infrastructure.config.ClockConfig;
import com.joblens.infrastructure.exception.ErrorResponseFactory;
import com.joblens.infrastructure.security.SecurityConfig;
import com.joblens.infrastructure.security.SecurityErrorHandler;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.searchprocess.domain.exception.ConfigurationToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.CvToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.SearchProcessNotFoundException;
import com.joblens.searchprocess.domain.service.SearchProcessService;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SearchProcessController.class)
@Import({SecurityConfig.class, SecurityErrorHandler.class, ErrorResponseFactory.class, ClockConfig.class})
class SearchProcessControllerTest {

    private static final String ACCESS_TOKEN = "valid-access-token";
    private static final AuthenticatedUser AUTHENTICATED_USER =
            new AuthenticatedUser(42L, UUID.fromString("3f2b8c1e-5d4a-4e6f-9a7b-1c2d3e4f5a6b"));
    private static final UUID SEARCH_PROCESS_ID = UUID.fromString("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
    private static final UUID CV_ID = UUID.fromString("5c4d3e2f-1a0b-4c9d-8e7f-6a5b4c3d2e1f");
    private static final String ASSIGN_CV_PATH = "/search-processes/" + SEARCH_PROCESS_ID + "/cv/" + CV_ID;
    private static final UUID CONFIGURATION_ID = UUID.fromString("7e6f5a4b-3c2d-4e1f-9a0b-8c7d6e5f4a3b");
    private static final String ASSIGN_CONFIGURATION_PATH =
            "/search-processes/" + SEARCH_PROCESS_ID + "/configuration/" + CONFIGURATION_ID;
    private static final String NAME = "Backend jobs";
    private static final String DESCRIPTION = "Java backend roles in Madrid";
    private static final String CREATE_JSON = """
            {"name": "Backend jobs", "description": "Java backend roles in Madrid"}
            """;
    private static final SearchProcessResponse SEARCH_PROCESS_RESPONSE = new SearchProcessResponse(
            SEARCH_PROCESS_ID, NAME, DESCRIPTION, SearchProcessStatus.ACTIVE, null, null,
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:00:00Z"));
    private static final SearchProcessResponse PAUSED_RESPONSE = new SearchProcessResponse(
            SEARCH_PROCESS_ID, NAME, DESCRIPTION, SearchProcessStatus.PAUSED, null, null,
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-20T12:30:00Z"));
    private static final SearchProcessResponse ASSIGNED_CV_RESPONSE = new SearchProcessResponse(
            SEARCH_PROCESS_ID, NAME, DESCRIPTION, SearchProcessStatus.ACTIVE, null, CV_ID,
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:00:00Z"));
    private static final SearchProcessResponse ASSIGNED_CONFIGURATION_RESPONSE = new SearchProcessResponse(
            SEARCH_PROCESS_ID, NAME, DESCRIPTION, SearchProcessStatus.ACTIVE, CONFIGURATION_ID, null,
            Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T10:00:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SearchProcessService searchProcessService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @BeforeEach
    void setUp() {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
    }

    // create

    @Test
    void create_validRequest_returns201WithProcessAndPassesUserNameAndDescription() throws Exception {
        when(searchProcessService.create(AUTHENTICATED_USER, NAME, DESCRIPTION)).thenReturn(SEARCH_PROCESS_RESPONSE);

        postJson(CREATE_JSON)
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(nullValue()))
                .andExpect(jsonPath("$.cvPublicId").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-15T10:00:00Z"));

        verify(searchProcessService).create(AUTHENTICATED_USER, NAME, DESCRIPTION);
    }

    @Test
    void create_blankName_returns400WithNameFieldError() throws Exception {
        expectValidationError(postJson("""
                {"name": " ", "description": "Java backend roles in Madrid"}
                """))
                .andExpect(jsonPath("$.details[*].field", hasItem("name")));

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void create_nameLongerThan255_returns400WithNameFieldError() throws Exception {
        expectValidationError(postJson("""
                {"name": "%s"}
                """.formatted("a".repeat(256))))
                .andExpect(jsonPath("$.details[*].field", hasItem("name")));

        verifyNoInteractions(searchProcessService);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 255})
    void create_nameAtLengthBoundary_returns201(int length) throws Exception {
        String name = "a".repeat(length);

        postJson("""
                {"name": "%s"}
                """.formatted(name))
                .andExpect(status().isCreated());

        verify(searchProcessService).create(AUTHENTICATED_USER, name, null);
    }

    @Test
    void create_descriptionLongerThan2000_returns400WithDescriptionFieldError() throws Exception {
        expectValidationError(postJson("""
                {"name": "Backend jobs", "description": "%s"}
                """.formatted("a".repeat(2001))))
                .andExpect(jsonPath("$.details[*].field", hasItem("description")));

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void create_descriptionAtLengthBoundary_returns201() throws Exception {
        String description = "a".repeat(2000);

        postJson("""
                {"name": "Backend jobs", "description": "%s"}
                """.formatted(description))
                .andExpect(status().isCreated());

        verify(searchProcessService).create(AUTHENTICATED_USER, NAME, description);
    }

    @Test
    void create_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(post("/search-processes")
                .contentType(MediaType.APPLICATION_JSON).content(CREATE_JSON)), "/search-processes");

        verifyNoInteractions(searchProcessService);
    }

    // list

    @Test
    void list_severalProcesses_returns200WithProcessesInServiceOrder() throws Exception {
        UUID otherId = UUID.fromString("1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e");
        when(searchProcessService.list(AUTHENTICATED_USER)).thenReturn(List.of(SEARCH_PROCESS_RESPONSE,
                new SearchProcessResponse(otherId, "Frontend jobs", null, SearchProcessStatus.PAUSED, null, null,
                        Instant.parse("2026-01-10T08:00:00Z"), Instant.parse("2026-01-12T09:00:00Z"))));

        mockMvc.perform(authenticated(get("/search-processes")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$[0].name").value(NAME))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[1].publicId").value(otherId.toString()))
                .andExpect(jsonPath("$[1].name").value("Frontend jobs"))
                .andExpect(jsonPath("$[1].status").value("PAUSED"));
    }

    @Test
    void list_noProcesses_returns200WithEmptyArray() throws Exception {
        when(searchProcessService.list(AUTHENTICATED_USER)).thenReturn(List.of());

        mockMvc.perform(authenticated(get("/search-processes")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void list_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/search-processes")), "/search-processes");

        verifyNoInteractions(searchProcessService);
    }

    // get

    @Test
    void get_ownProcess_returns200WithProcessAndPassesUserAndPublicId() throws Exception {
        when(searchProcessService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID)).thenReturn(SEARCH_PROCESS_RESPONSE);

        mockMvc.perform(authenticated(get("/search-processes/" + SEARCH_PROCESS_ID)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(nullValue()))
                .andExpect(jsonPath("$.cvPublicId").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-15T10:00:00Z"));

        verify(searchProcessService).get(AUTHENTICATED_USER, SEARCH_PROCESS_ID);
    }

    @Test
    void get_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(get("/search-processes/not-a-uuid"))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", "/search-processes/not-a-uuid");

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void get_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(searchProcessService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID))
                .thenThrow(new SearchProcessNotFoundException());

        expectError(mockMvc.perform(authenticated(get("/search-processes/" + SEARCH_PROCESS_ID))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", "/search-processes/" + SEARCH_PROCESS_ID);
    }

    @Test
    void get_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/search-processes/" + SEARCH_PROCESS_ID)),
                "/search-processes/" + SEARCH_PROCESS_ID);

        verifyNoInteractions(searchProcessService);
    }

    // update

    @Test
    void update_validRequest_returns200WithProcessAndPassesUserPublicIdNameAndDescription() throws Exception {
        when(searchProcessService.update(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, DESCRIPTION))
                .thenReturn(SEARCH_PROCESS_RESPONSE);

        putJson(SEARCH_PROCESS_ID, CREATE_JSON)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(nullValue()))
                .andExpect(jsonPath("$.cvPublicId").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-15T10:00:00Z"));

        verify(searchProcessService).update(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, DESCRIPTION);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"name": " ", "description": "Java backend roles in Madrid"}
            """,
            """
            {"description": "Java backend roles in Madrid"}
            """})
    void update_blankOrMissingName_returns400WithNameFieldError(String body) throws Exception {
        expectError(putJson(SEARCH_PROCESS_ID, body), 400, "VALIDATION_ERROR", "Validation failed for the request",
                "/search-processes/" + SEARCH_PROCESS_ID)
                .andExpect(jsonPath("$.details[*].field", hasItem("name")));

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void update_nameLongerThan255_returns400WithNameFieldError() throws Exception {
        expectError(putJson(SEARCH_PROCESS_ID, """
                {"name": "%s"}
                """.formatted("a".repeat(256))), 400, "VALIDATION_ERROR", "Validation failed for the request",
                "/search-processes/" + SEARCH_PROCESS_ID)
                .andExpect(jsonPath("$.details[*].field", hasItem("name")));

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void update_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(put("/search-processes/not-a-uuid"))
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_JSON)), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", "/search-processes/not-a-uuid");

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void update_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(searchProcessService.update(AUTHENTICATED_USER, SEARCH_PROCESS_ID, NAME, DESCRIPTION))
                .thenThrow(new SearchProcessNotFoundException());

        expectError(putJson(SEARCH_PROCESS_ID, CREATE_JSON), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", "/search-processes/" + SEARCH_PROCESS_ID);
    }

    @Test
    void update_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(put("/search-processes/" + SEARCH_PROCESS_ID)
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_JSON)),
                "/search-processes/" + SEARCH_PROCESS_ID);

        verifyNoInteractions(searchProcessService);
    }

    // pause

    @Test
    void pause_ownProcess_returns200WithProcessAndPassesUserAndPublicId() throws Exception {
        when(searchProcessService.pause(AUTHENTICATED_USER, SEARCH_PROCESS_ID)).thenReturn(PAUSED_RESPONSE);

        mockMvc.perform(authenticated(post("/search-processes/" + SEARCH_PROCESS_ID + "/pause")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.status").value("PAUSED"))
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(nullValue()))
                .andExpect(jsonPath("$.cvPublicId").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-20T12:30:00Z"));

        verify(searchProcessService).pause(AUTHENTICATED_USER, SEARCH_PROCESS_ID);
    }

    @Test
    void pause_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(post("/search-processes/not-a-uuid/pause"))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", "/search-processes/not-a-uuid/pause");

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void pause_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(searchProcessService.pause(AUTHENTICATED_USER, SEARCH_PROCESS_ID))
                .thenThrow(new SearchProcessNotFoundException());

        expectError(mockMvc.perform(authenticated(post("/search-processes/" + SEARCH_PROCESS_ID + "/pause"))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found",
                "/search-processes/" + SEARCH_PROCESS_ID + "/pause");
    }

    @Test
    void pause_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(post("/search-processes/" + SEARCH_PROCESS_ID + "/pause")),
                "/search-processes/" + SEARCH_PROCESS_ID + "/pause");

        verifyNoInteractions(searchProcessService);
    }

    // resume

    @Test
    void resume_ownProcess_returns200WithProcessAndPassesUserAndPublicId() throws Exception {
        when(searchProcessService.resume(AUTHENTICATED_USER, SEARCH_PROCESS_ID)).thenReturn(SEARCH_PROCESS_RESPONSE);

        mockMvc.perform(authenticated(post("/search-processes/" + SEARCH_PROCESS_ID + "/resume")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(nullValue()))
                .andExpect(jsonPath("$.cvPublicId").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-15T10:00:00Z"));

        verify(searchProcessService).resume(AUTHENTICATED_USER, SEARCH_PROCESS_ID);
    }

    @Test
    void resume_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(post("/search-processes/not-a-uuid/resume"))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", "/search-processes/not-a-uuid/resume");

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void resume_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(searchProcessService.resume(AUTHENTICATED_USER, SEARCH_PROCESS_ID))
                .thenThrow(new SearchProcessNotFoundException());

        expectError(mockMvc.perform(authenticated(post("/search-processes/" + SEARCH_PROCESS_ID + "/resume"))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found",
                "/search-processes/" + SEARCH_PROCESS_ID + "/resume");
    }

    @Test
    void resume_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(post("/search-processes/" + SEARCH_PROCESS_ID + "/resume")),
                "/search-processes/" + SEARCH_PROCESS_ID + "/resume");

        verifyNoInteractions(searchProcessService);
    }

    // assignCv

    @Test
    void assignCv_ownProcessAndCv_returns200WithProcessAndPassesUserPublicIdAndCvPublicId() throws Exception {
        when(searchProcessService.assignCv(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CV_ID))
                .thenReturn(ASSIGNED_CV_RESPONSE);

        mockMvc.perform(authenticated(put(ASSIGN_CV_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(nullValue()))
                .andExpect(jsonPath("$.cvPublicId").value(CV_ID.toString()))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-15T10:00:00Z"));

        verify(searchProcessService).assignCv(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CV_ID);
    }

    @Test
    void assignCv_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/search-processes/not-a-uuid/cv/" + CV_ID;

        expectError(mockMvc.perform(authenticated(put(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void assignCv_invalidCvPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/search-processes/" + SEARCH_PROCESS_ID + "/cv/not-a-uuid";

        expectError(mockMvc.perform(authenticated(put(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void assignCv_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(searchProcessService.assignCv(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CV_ID))
                .thenThrow(new SearchProcessNotFoundException());

        expectError(mockMvc.perform(authenticated(put(ASSIGN_CV_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", ASSIGN_CV_PATH);
    }

    // Also covers another user's CV: the service reports both cases with the same exception.
    @Test
    void assignCv_cvNotFound_returns404CvNotFound() throws Exception {
        when(searchProcessService.assignCv(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CV_ID))
                .thenThrow(new CvToAssignNotFoundException());

        expectError(mockMvc.perform(authenticated(put(ASSIGN_CV_PATH))), 404,
                "CV_NOT_FOUND", "CV not found", ASSIGN_CV_PATH);
    }

    @Test
    void assignCv_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(put(ASSIGN_CV_PATH)), ASSIGN_CV_PATH);

        verifyNoInteractions(searchProcessService);
    }

    // assignConfiguration

    @Test
    void assignConfiguration_ownProcessAndConfiguration_returns200WithProcessAndPassesUserPublicIdAndConfigurationPublicId()
            throws Exception {
        when(searchProcessService.assignConfiguration(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CONFIGURATION_ID))
                .thenReturn(ASSIGNED_CONFIGURATION_RESPONSE);

        mockMvc.perform(authenticated(put(ASSIGN_CONFIGURATION_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(SEARCH_PROCESS_ID.toString()))
                .andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentConfigurationPublicId").value(CONFIGURATION_ID.toString()))
                .andExpect(jsonPath("$.cvPublicId").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-15T10:00:00Z"));

        verify(searchProcessService).assignConfiguration(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CONFIGURATION_ID);
    }

    @Test
    void assignConfiguration_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/search-processes/not-a-uuid/configuration/" + CONFIGURATION_ID;

        expectError(mockMvc.perform(authenticated(put(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void assignConfiguration_invalidConfigurationPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/search-processes/" + SEARCH_PROCESS_ID + "/configuration/not-a-uuid";

        expectError(mockMvc.perform(authenticated(put(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void assignConfiguration_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(searchProcessService.assignConfiguration(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CONFIGURATION_ID))
                .thenThrow(new SearchProcessNotFoundException());

        expectError(mockMvc.perform(authenticated(put(ASSIGN_CONFIGURATION_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", ASSIGN_CONFIGURATION_PATH);
    }

    // Also covers another process's configuration: the service reports both cases with the same exception.
    @Test
    void assignConfiguration_configurationNotFound_returns404ConfigurationNotFound() throws Exception {
        when(searchProcessService.assignConfiguration(AUTHENTICATED_USER, SEARCH_PROCESS_ID, CONFIGURATION_ID))
                .thenThrow(new ConfigurationToAssignNotFoundException());

        expectError(mockMvc.perform(authenticated(put(ASSIGN_CONFIGURATION_PATH))), 404,
                "CONFIGURATION_NOT_FOUND", "Configuration not found", ASSIGN_CONFIGURATION_PATH);
    }

    @Test
    void assignConfiguration_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(put(ASSIGN_CONFIGURATION_PATH)), ASSIGN_CONFIGURATION_PATH);

        verifyNoInteractions(searchProcessService);
    }

    // delete

    @Test
    void delete_ownProcess_returns204AndPassesUserAndPublicId() throws Exception {
        mockMvc.perform(authenticated(delete("/search-processes/" + SEARCH_PROCESS_ID)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(searchProcessService).delete(AUTHENTICATED_USER, SEARCH_PROCESS_ID);
    }

    @Test
    void delete_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(delete("/search-processes/not-a-uuid"))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", "/search-processes/not-a-uuid");

        verifyNoInteractions(searchProcessService);
    }

    @Test
    void delete_processNotFound_returns404SearchProcessNotFound() throws Exception {
        doThrow(new SearchProcessNotFoundException()).when(searchProcessService)
                .delete(AUTHENTICATED_USER, SEARCH_PROCESS_ID);

        expectError(mockMvc.perform(authenticated(delete("/search-processes/" + SEARCH_PROCESS_ID))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", "/search-processes/" + SEARCH_PROCESS_ID);
    }

    @Test
    void delete_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(delete("/search-processes/" + SEARCH_PROCESS_ID)),
                "/search-processes/" + SEARCH_PROCESS_ID);

        verifyNoInteractions(searchProcessService);
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B authenticated(B request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN);
    }

    private ResultActions postJson(String body) throws Exception {
        return mockMvc.perform(authenticated(post("/search-processes"))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions putJson(UUID publicId, String body) throws Exception {
        return mockMvc.perform(authenticated(put("/search-processes/" + publicId))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void expectUnauthorized(ResultActions result, String path) throws Exception {
        expectError(result, 401, "ACCESS_TOKEN_INVALID", "The access token is invalid or has expired", path);
    }

    private ResultActions expectValidationError(ResultActions result) throws Exception {
        return expectError(result, 400, "VALIDATION_ERROR", "Validation failed for the request", "/search-processes");
    }

    private ResultActions expectError(ResultActions result, int status, String code, String message,
                                      String path) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
