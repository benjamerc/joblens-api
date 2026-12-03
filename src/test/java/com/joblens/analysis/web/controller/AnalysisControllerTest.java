package com.joblens.analysis.web.controller;

import com.joblens.analysis.domain.exception.AnalysisAlreadyExistsException;
import com.joblens.analysis.domain.exception.AnalysisLimitExceededException;
import com.joblens.analysis.domain.exception.AnalysisUnavailableException;
import com.joblens.analysis.domain.exception.OfferForAnalysisNotFoundException;
import com.joblens.analysis.domain.exception.SearchProcessForAnalysisNotFoundException;
import com.joblens.analysis.domain.exception.SearchProcessWithoutConfigurationForAnalysisException;
import com.joblens.analysis.domain.exception.SearchProcessWithoutCvException;
import com.joblens.analysis.domain.service.AnalysisService;
import com.joblens.analysis.web.dto.response.AnalysisResponse;
import com.joblens.analysis.web.dto.response.AnalysisResultResponse;
import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.TestAuth.ACCESS_TOKEN;
import static com.joblens.support.TestAuth.AUTHENTICATED_USER;
import static com.joblens.support.TestAuth.authenticated;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AnalysisController.class)
@ImportWebSecurity
class AnalysisControllerTest {

    private static final UUID SEARCH_PROCESS_ID = UUID.fromString("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
    private static final UUID OFFER_ID = UUID.fromString("3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f");
    private static final UUID CONFIGURATION_ID = UUID.fromString("5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a");
    private static final UUID CV_ID = UUID.fromString("2a3b4c5d-6e7f-4a8b-9c0d-1e2f3a4b5c6d");
    private static final String ANALYSES_PATH =
            "/api/v1/search-processes/" + SEARCH_PROCESS_ID + "/offers/" + OFFER_ID + "/analyses";
    private static final AnalysisResultResponse RESULT = new AnalysisResultResponse("Encaja con lo que buscas",
            "Destaca Spring Boot", "Cinco años con Java", "No muestras Kubernetes", "Añade tus APIs REST");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalysisService analysisService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @BeforeEach
    void setUp() {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
    }

    // list

    // STRICT comparison also fails on extra fields, so internal ids must be absent.
    @Test
    void list_severalAnalyses_returns200WithAnalysesInServiceOrder() throws Exception {
        UUID otherConfigurationId = UUID.fromString("7e8f9a0b-1c2d-4e3f-9a4b-5c6d7e8f9a0b");
        when(analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID)).thenReturn(List.of(
                new AnalysisResponse(CONFIGURATION_ID, "Java Madrid", CV_ID, "cv-java.pdf", RESULT,
                        Instant.parse("2026-02-02T09:00:00Z")),
                new AnalysisResponse(otherConfigurationId, "Java Remote", CV_ID, "cv-java.pdf", RESULT,
                        Instant.parse("2026-02-01T09:00:00Z"))));

        mockMvc.perform(authenticated(get(ANALYSES_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        [{"configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                          "configurationName": "Java Madrid",
                          "cvPublicId": "2a3b4c5d-6e7f-4a8b-9c0d-1e2f3a4b5c6d", "cvFileName": "cv-java.pdf",
                          "result": {"relevance": "Encaja con lo que buscas", "applicationTips": "Destaca Spring Boot",
                                     "cvStrengths": "Cinco años con Java", "cvGaps": "No muestras Kubernetes",
                                     "cvSuggestions": "Añade tus APIs REST"},
                          "analyzedAt": "2026-02-02T09:00:00Z"},
                         {"configurationPublicId": "7e8f9a0b-1c2d-4e3f-9a4b-5c6d7e8f9a0b",
                          "configurationName": "Java Remote",
                          "cvPublicId": "2a3b4c5d-6e7f-4a8b-9c0d-1e2f3a4b5c6d", "cvFileName": "cv-java.pdf",
                          "result": {"relevance": "Encaja con lo que buscas", "applicationTips": "Destaca Spring Boot",
                                     "cvStrengths": "Cinco años con Java", "cvGaps": "No muestras Kubernetes",
                                     "cvSuggestions": "Añade tus APIs REST"},
                          "analyzedAt": "2026-02-01T09:00:00Z"}]
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void list_noAnalyses_returns200WithEmptyArray() throws Exception {
        when(analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID)).thenReturn(List.of());

        mockMvc.perform(authenticated(get(ANALYSES_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]", JsonCompareMode.STRICT));
    }

    @Test
    void list_invalidOfferPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/" + SEARCH_PROCESS_ID + "/offers/not-a-uuid/analyses";

        expectError(mockMvc.perform(authenticated(get(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(analysisService);
    }

    @Test
    void list_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new SearchProcessForAnalysisNotFoundException());

        expectError(mockMvc.perform(authenticated(get(ANALYSES_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", ANALYSES_PATH);
    }

    @Test
    void list_offerNotFound_returns404OfferNotFound() throws Exception {
        when(analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new OfferForAnalysisNotFoundException());

        expectError(mockMvc.perform(authenticated(get(ANALYSES_PATH))), 404,
                "OFFER_NOT_FOUND", "Offer not found", ANALYSES_PATH);
    }

    @Test
    void list_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get(ANALYSES_PATH)), ANALYSES_PATH);

        verifyNoInteractions(analysisService);
    }

    // generate

    // STRICT comparison also fails on extra fields, so internal ids must be absent from the analysis.
    @Test
    void generate_ownProcessAndOffer_returns201WithNewAnalysis() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID)).thenReturn(
                new AnalysisResponse(CONFIGURATION_ID, "Java Madrid", CV_ID, "cv-java.pdf", RESULT,
                        Instant.parse("2026-02-01T09:00:00Z")));

        mockMvc.perform(authenticated(post(ANALYSES_PATH)))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                         "configurationName": "Java Madrid",
                         "cvPublicId": "2a3b4c5d-6e7f-4a8b-9c0d-1e2f3a4b5c6d", "cvFileName": "cv-java.pdf",
                         "result": {"relevance": "Encaja con lo que buscas", "applicationTips": "Destaca Spring Boot",
                                    "cvStrengths": "Cinco años con Java", "cvGaps": "No muestras Kubernetes",
                                    "cvSuggestions": "Añade tus APIs REST"},
                         "analyzedAt": "2026-02-01T09:00:00Z"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void generate_invalidSearchProcessPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/not-a-uuid/offers/" + OFFER_ID + "/analyses";

        expectError(mockMvc.perform(authenticated(post(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(analysisService);
    }

    @Test
    void generate_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new SearchProcessForAnalysisNotFoundException());

        expectError(mockMvc.perform(authenticated(post(ANALYSES_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", ANALYSES_PATH);
    }

    @Test
    void generate_offerNotFound_returns404OfferNotFound() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new OfferForAnalysisNotFoundException());

        expectError(mockMvc.perform(authenticated(post(ANALYSES_PATH))), 404,
                "OFFER_NOT_FOUND", "Offer not found", ANALYSES_PATH);
    }

    @Test
    void generate_processWithoutConfiguration_returns409SearchProcessWithoutConfiguration() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new SearchProcessWithoutConfigurationForAnalysisException());

        expectError(mockMvc.perform(authenticated(post(ANALYSES_PATH))), 409,
                "SEARCH_PROCESS_WITHOUT_CONFIGURATION", "The search process has no configuration", ANALYSES_PATH);
    }

    @Test
    void generate_processWithoutCv_returns409SearchProcessWithoutCv() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new SearchProcessWithoutCvException());

        expectError(mockMvc.perform(authenticated(post(ANALYSES_PATH))), 409,
                "SEARCH_PROCESS_WITHOUT_CV", "The search process has no CV", ANALYSES_PATH);
    }

    @Test
    void generate_analysisAlreadyExists_returns409AnalysisAlreadyExists() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new AnalysisAlreadyExistsException());

        expectError(mockMvc.perform(authenticated(post(ANALYSES_PATH))), 409, "ANALYSIS_ALREADY_EXISTS",
                "The offer is already analyzed with the current configuration and CV of the search process",
                ANALYSES_PATH);
    }

    @Test
    void generate_analysisLimitExceeded_returns429AnalysisLimitExceeded() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new AnalysisLimitExceededException());

        expectError(mockMvc.perform(authenticated(post(ANALYSES_PATH))), 429, "ANALYSIS_LIMIT_EXCEEDED",
                "You have reached the maximum number of offer analyses allowed per day. Please try again later",
                ANALYSES_PATH);
    }

    @Test
    void generate_analysisUnavailable_returns503AnalysisUnavailable() throws Exception {
        when(analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new AnalysisUnavailableException());

        expectError(mockMvc.perform(authenticated(post(ANALYSES_PATH))), 503, "ANALYSIS_UNAVAILABLE",
                "The offer could not be analyzed right now. Please try again later", ANALYSES_PATH);
    }

    @Test
    void generate_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(post(ANALYSES_PATH)), ANALYSES_PATH);

        verifyNoInteractions(analysisService);
    }
}
