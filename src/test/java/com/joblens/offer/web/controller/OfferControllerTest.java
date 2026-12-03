package com.joblens.offer.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.infrastructure.web.PageResponse;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.EvaluationAlreadyExistsException;
import com.joblens.offer.domain.exception.EvaluationLimitExceededException;
import com.joblens.offer.domain.exception.EvaluationUnavailableException;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessWithoutConfigurationException;
import com.joblens.offer.domain.service.OfferService;
import com.joblens.offer.domain.service.OfferSort;
import com.joblens.offer.web.dto.response.OfferDetailResponse;
import com.joblens.offer.web.dto.response.OfferEvaluationResponse;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.TestAuth.ACCESS_TOKEN;
import static com.joblens.support.TestAuth.AUTHENTICATED_USER;
import static com.joblens.support.TestAuth.authenticated;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OfferController.class)
@ImportWebSecurity
class OfferControllerTest {

    private static final UUID SEARCH_PROCESS_ID = UUID.fromString("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
    private static final UUID OFFER_ID = UUID.fromString("3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f");
    private static final UUID CONFIGURATION_ID = UUID.fromString("5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a");
    private static final String OFFERS_PATH = "/api/v1/search-processes/" + SEARCH_PROCESS_ID + "/offers";
    private static final String OFFER_PATH = OFFERS_PATH + "/" + OFFER_ID;
    private static final String EVALUATIONS_PATH = OFFER_PATH + "/evaluations";
    private static final OfferSort DEFAULT_SORT = new OfferSort(OfferSort.Field.RECEIVED_AT, Sort.Direction.DESC);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OfferService offerService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @BeforeEach
    void setUp() {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
    }

    // list

    // STRICT comparison also fails on extra fields, so description, url and internal ids must be absent.
    @Test
    void list_severalOffers_returns200WithOfferSummariesInServiceOrder() throws Exception {
        UUID otherId = UUID.fromString("1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e");
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null, DEFAULT_SORT, 0, 20)).thenReturn(page(
                new OfferSummaryResponse(OFFER_ID, "Java developer", "Java, Spring Boot, PostgreSQL", "3-5 years",
                        "Madrid", WorkMode.HYBRID, "LinkedIn", "Acme", Instant.parse("2026-01-05T08:00:00Z"),
                        Instant.parse("2026-01-15T10:00:00Z"), new BigDecimal("87.50"),
                        "Encaja con Java y Spring Boot", true, CONFIGURATION_ID, "Java Madrid", true),
                new OfferSummaryResponse(otherId, "Kotlin developer", "Kotlin", "1-3 years", "Barcelona",
                        WorkMode.REMOTE, "InfoJobs", "Globex", Instant.parse("2026-01-02T08:00:00Z"),
                        Instant.parse("2026-01-10T08:00:00Z"), new BigDecimal("60.00"), "Pide Kotlin, no Java",
                        false, CONFIGURATION_ID, "Java Madrid", false)));

        mockMvc.perform(authenticated(get(OFFERS_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"content": [
                          {"publicId": "3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f", "title": "Java developer",
                           "technologies": "Java, Spring Boot, PostgreSQL", "experience": "3-5 years",
                           "location": "Madrid", "workMode": "HYBRID", "jobPlatform": "LinkedIn",
                           "advertiser": "Acme", "publicationDate": "2026-01-05T08:00:00Z",
                           "receivedAt": "2026-01-15T10:00:00Z", "score": 87.50,
                           "justification": "Encaja con Java y Spring Boot", "unread": true,
                           "configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                           "configurationName": "Java Madrid", "favourite": true},
                          {"publicId": "1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e", "title": "Kotlin developer",
                           "technologies": "Kotlin", "experience": "1-3 years", "location": "Barcelona",
                           "workMode": "REMOTE", "jobPlatform": "InfoJobs", "advertiser": "Globex",
                           "publicationDate": "2026-01-02T08:00:00Z", "receivedAt": "2026-01-10T08:00:00Z",
                           "score": 60.00, "justification": "Pide Kotlin, no Java", "unread": false,
                           "configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                           "configurationName": "Java Madrid", "favourite": false}],
                         "page": 0, "size": 20, "totalElements": 2, "totalPages": 1}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void list_noOffers_returns200WithEmptyArray() throws Exception {
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null, DEFAULT_SORT, 0, 20)).thenReturn(page());

        mockMvc.perform(authenticated(get(OFFERS_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"content": []}
                        """));
    }

    // The mock returns no body for any other filter value, so the body proves which value reached the service.
    @Test
    void list_favouriteTrue_passesTrueFilterToService() throws Exception {
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, true, DEFAULT_SORT, 0, 20))
                .thenReturn(page(summary(true)));

        mockMvc.perform(authenticated(get(OFFERS_PATH).param("favourite", "true")))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"content": [{"publicId": "3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f", "favourite": true}]}
                        """));
    }

    @Test
    void list_favouriteFalse_passesFalseFilterToService() throws Exception {
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, false, DEFAULT_SORT, 0, 20))
                .thenReturn(page(summary(false)));

        mockMvc.perform(authenticated(get(OFFERS_PATH).param("favourite", "false")))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"content": [{"publicId": "3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f", "favourite": false}]}
                        """));
    }

    @Test
    void list_invalidFavourite_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(get(OFFERS_PATH).param("favourite", "maybe"))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", OFFERS_PATH);

        verifyNoInteractions(offerService);
    }

    @Test
    void list_noSort_passesReceivedAtDescToService() throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH)))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null,
                new OfferSort(OfferSort.Field.RECEIVED_AT, Sort.Direction.DESC), 0, 20);
    }

    @Test
    void list_emptySort_passesReceivedAtDescToService() throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("sort", "")))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null,
                new OfferSort(OfferSort.Field.RECEIVED_AT, Sort.Direction.DESC), 0, 20);
    }

    // Values that only parse through OfferSortConverter, so they also prove the slice registers it.
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            receivedAt,asc       | RECEIVED_AT      | ASC
            receivedAt,desc      | RECEIVED_AT      | DESC
            publicationDate,asc  | PUBLICATION_DATE | ASC
            publicationDate,desc | PUBLICATION_DATE | DESC
            score,asc            | SCORE            | ASC
            score,desc           | SCORE            | DESC
            """)
    void list_validSort_passesParsedSortToService(String sort, OfferSort.Field field, Sort.Direction direction)
            throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("sort", sort)))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null, new OfferSort(field, direction), 0,
                20);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            score,ASC  | ASC
            score,Desc | DESC
            """)
    void list_sortDirectionInAnyCase_passesDirectionToService(String sort, Sort.Direction direction)
            throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("sort", sort)))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null,
                new OfferSort(OfferSort.Field.SCORE, direction), 0, 20);
    }

    @Test
    void list_sortWithoutDirection_passesDescToService() throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("sort", "score")))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null,
                new OfferSort(OfferSort.Field.SCORE, Sort.Direction.DESC), 0, 20);
    }

    @Test
    void list_sortAndFavourite_passesBothToService() throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("sort", "publicationDate,asc")
                        .param("favourite", "true")))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, true,
                new OfferSort(OfferSort.Field.PUBLICATION_DATE, Sort.Direction.ASC), 0, 20);
    }

    // The stub matches only page 0 and size 20; any other values get no body and fail the JSON check.
    @Test
    void list_noPageOrSize_passesDefaultsToServiceAndReturnsPageBody() throws Exception {
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null, DEFAULT_SORT, 0, 20))
                .thenReturn(new PageResponse<>(List.of(summary(false)), 0, 20, 41, 3));

        mockMvc.perform(authenticated(get(OFFERS_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"content": [{"publicId": "3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f"}],
                         "page": 0, "size": 20, "totalElements": 41, "totalPages": 3}
                        """));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            0 | 1
            2 | 50
            7 | 100
            """)
    void list_validPageAndSize_passesThemToService(int page, int size) throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("page", String.valueOf(page))
                        .param("size", String.valueOf(size))))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null, DEFAULT_SORT, page, size);
    }

    @Test
    void list_pageSizeFavouriteAndSort_passesAllToService() throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("page", "1").param("size", "10")
                        .param("favourite", "true").param("sort", "score,asc")))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, true,
                new OfferSort(OfferSort.Field.SCORE, Sort.Direction.ASC), 1, 10);
    }

    @Test
    void list_emptyPageAndSize_passesDefaultsToService() throws Exception {
        mockMvc.perform(authenticated(get(OFFERS_PATH).param("page", "").param("size", "")))
                .andExpect(status().isOk());

        verify(offerService).list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null, DEFAULT_SORT, 0, 20);
    }

    // expectError checks the code, message, path and timestamp of our ApiError, which Spring's default 400
    // response for these exceptions does not have.
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            page | -1
            size | 0
            size | 101
            page | abc
            size | abc
            """)
    void list_invalidPageOrSize_returns400InvalidRequestParameter(String param, String value) throws Exception {
        expectError(mockMvc.perform(authenticated(get(OFFERS_PATH).param(param, value))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", OFFERS_PATH);

        verifyNoInteractions(offerService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"pepe", "Score", "score,up", "score,", "score,asc,x"})
    void list_invalidSort_returns400InvalidRequestParameter(String sort) throws Exception {
        expectError(mockMvc.perform(authenticated(get(OFFERS_PATH).param("sort", sort))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", OFFERS_PATH);

        verifyNoInteractions(offerService);
    }

    @Test
    void list_invalidSearchProcessPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/not-a-uuid/offers";

        expectError(mockMvc.perform(authenticated(get(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(offerService);
    }

    @Test
    void list_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID, null, DEFAULT_SORT, 0, 20))
                .thenThrow(new SearchProcessForOfferNotFoundException());

        expectError(mockMvc.perform(authenticated(get(OFFERS_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", OFFERS_PATH);
    }

    @Test
    void list_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get(OFFERS_PATH)), OFFERS_PATH);

        verifyNoInteractions(offerService);
    }

    // get

    // STRICT comparison also fails on extra fields, so internal ids must be absent from the offer and evaluations.
    @Test
    void get_ownProcessAndOffer_returns200WithOfferDetailAndEvaluations() throws Exception {
        UUID olderConfigurationId = UUID.fromString("7e8f9a0b-1c2d-4e3f-9a4b-5c6d7e8f9a0b");
        when(offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID)).thenReturn(
                new OfferDetailResponse(OFFER_ID, "Java developer", "Build REST APIs",
                        "https://jobs.example.com/offers/123", "Java, Spring Boot, PostgreSQL", "3-5 years",
                        "Madrid", WorkMode.HYBRID, "LinkedIn", "Acme", Instant.parse("2026-01-05T08:00:00Z"),
                        Instant.parse("2026-01-15T10:00:00Z"), new BigDecimal("87.50"),
                        "Encaja con Java y Spring Boot", CONFIGURATION_ID, "Java Madrid", true, List.of(
                                new OfferEvaluationResponse(CONFIGURATION_ID, "Java Madrid", new BigDecimal("87.50"),
                                        "Encaja con Java y Spring Boot", Instant.parse("2026-01-15T10:00:00Z")),
                                new OfferEvaluationResponse(olderConfigurationId, "Java Remote",
                                        new BigDecimal("60.00"), "Remoto, pero sin Spring Boot",
                                        Instant.parse("2026-01-10T08:00:00Z")))));

        mockMvc.perform(authenticated(get(OFFER_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"publicId": "3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f", "title": "Java developer",
                         "description": "Build REST APIs", "url": "https://jobs.example.com/offers/123",
                         "technologies": "Java, Spring Boot, PostgreSQL", "experience": "3-5 years",
                         "location": "Madrid", "workMode": "HYBRID", "jobPlatform": "LinkedIn",
                         "advertiser": "Acme", "publicationDate": "2026-01-05T08:00:00Z",
                         "receivedAt": "2026-01-15T10:00:00Z", "score": 87.50,
                         "justification": "Encaja con Java y Spring Boot",
                         "configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                         "configurationName": "Java Madrid", "favourite": true,
                         "evaluations": [
                             {"configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                              "configurationName": "Java Madrid", "score": 87.50,
                              "justification": "Encaja con Java y Spring Boot",
                              "evaluatedAt": "2026-01-15T10:00:00Z"},
                             {"configurationPublicId": "7e8f9a0b-1c2d-4e3f-9a4b-5c6d7e8f9a0b",
                              "configurationName": "Java Remote", "score": 60.00,
                              "justification": "Remoto, pero sin Spring Boot",
                              "evaluatedAt": "2026-01-10T08:00:00Z"}]}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void get_invalidOfferPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = OFFERS_PATH + "/not-a-uuid";

        expectError(mockMvc.perform(authenticated(get(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(offerService);
    }

    @Test
    void get_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new SearchProcessForOfferNotFoundException());

        expectError(mockMvc.perform(authenticated(get(OFFER_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", OFFER_PATH);
    }

    // Also covers an offer not linked to this process: the service reports both cases with the same exception.
    @Test
    void get_offerNotFound_returns404OfferNotFound() throws Exception {
        when(offerService.get(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new OfferNotFoundException());

        expectError(mockMvc.perform(authenticated(get(OFFER_PATH))), 404,
                "OFFER_NOT_FOUND", "Offer not found", OFFER_PATH);
    }

    @Test
    void get_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get(OFFER_PATH)), OFFER_PATH);

        verifyNoInteractions(offerService);
    }

    // evaluate

    // STRICT comparison also fails on extra fields, so internal ids must be absent from the evaluation.
    @Test
    void evaluate_ownProcessAndOffer_returns201WithNewEvaluation() throws Exception {
        when(offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID)).thenReturn(
                new OfferEvaluationResponse(CONFIGURATION_ID, "Java Madrid", new BigDecimal("88"),
                        "Encaja con Java y Spring Boot", Instant.parse("2026-02-01T09:00:00Z")));

        mockMvc.perform(authenticated(post(EVALUATIONS_PATH)))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                         "configurationName": "Java Madrid", "score": 88,
                         "justification": "Encaja con Java y Spring Boot",
                         "evaluatedAt": "2026-02-01T09:00:00Z"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void evaluate_invalidOfferPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = OFFERS_PATH + "/not-a-uuid/evaluations";

        expectError(mockMvc.perform(authenticated(post(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(offerService);
    }

    @Test
    void evaluate_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new SearchProcessForOfferNotFoundException());

        expectError(mockMvc.perform(authenticated(post(EVALUATIONS_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", EVALUATIONS_PATH);
    }

    @Test
    void evaluate_offerNotFound_returns404OfferNotFound() throws Exception {
        when(offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new OfferNotFoundException());

        expectError(mockMvc.perform(authenticated(post(EVALUATIONS_PATH))), 404,
                "OFFER_NOT_FOUND", "Offer not found", EVALUATIONS_PATH);
    }

    @Test
    void evaluate_processWithoutConfiguration_returns409SearchProcessWithoutConfiguration() throws Exception {
        when(offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new SearchProcessWithoutConfigurationException());

        expectError(mockMvc.perform(authenticated(post(EVALUATIONS_PATH))), 409,
                "SEARCH_PROCESS_WITHOUT_CONFIGURATION", "The search process has no configuration", EVALUATIONS_PATH);
    }

    @Test
    void evaluate_evaluationAlreadyExists_returns409EvaluationAlreadyExists() throws Exception {
        when(offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new EvaluationAlreadyExistsException());

        expectError(mockMvc.perform(authenticated(post(EVALUATIONS_PATH))), 409, "EVALUATION_ALREADY_EXISTS",
                "The offer is already evaluated with the current configuration of the search process",
                EVALUATIONS_PATH);
    }

    @Test
    void evaluate_evaluationUnavailable_returns503EvaluationUnavailable() throws Exception {
        when(offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new EvaluationUnavailableException());

        expectError(mockMvc.perform(authenticated(post(EVALUATIONS_PATH))), 503, "EVALUATION_UNAVAILABLE",
                "The offer could not be evaluated right now. Please try again later", EVALUATIONS_PATH);
    }

    @Test
    void evaluate_evaluationLimitExceeded_returns429EvaluationLimitExceeded() throws Exception {
        when(offerService.evaluate(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID))
                .thenThrow(new EvaluationLimitExceededException());

        expectError(mockMvc.perform(authenticated(post(EVALUATIONS_PATH))), 429, "EVALUATION_LIMIT_EXCEEDED",
                "You have reached the maximum number of offer evaluations allowed per day. Please try again later",
                EVALUATIONS_PATH);
    }

    @Test
    void evaluate_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(post(EVALUATIONS_PATH)), EVALUATIONS_PATH);

        verifyNoInteractions(offerService);
    }

    // A single page of the default request holding exactly these offers.
    private PageResponse<OfferSummaryResponse> page(OfferSummaryResponse... offers) {
        return new PageResponse<>(List.of(offers), 0, 20, offers.length, 1);
    }

    private OfferSummaryResponse summary(boolean favourite) {
        return new OfferSummaryResponse(OFFER_ID, "Java developer", "Java, Spring Boot, PostgreSQL", "3-5 years",
                "Madrid", WorkMode.HYBRID, "LinkedIn", "Acme", Instant.parse("2026-01-05T08:00:00Z"),
                Instant.parse("2026-01-15T10:00:00Z"), new BigDecimal("87.50"), "Encaja con Java y Spring Boot",
                true, CONFIGURATION_ID, "Java Madrid", favourite);
    }
}
