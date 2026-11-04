package com.joblens.offer.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.service.OfferService;
import com.joblens.offer.web.dto.response.OfferSummaryResponse;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OfferController.class)
@ImportWebSecurity
class OfferControllerTest {

    private static final UUID SEARCH_PROCESS_ID = UUID.fromString("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
    private static final UUID OFFER_ID = UUID.fromString("3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f");
    private static final UUID CONFIGURATION_ID = UUID.fromString("5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a");
    private static final String OFFERS_PATH = "/search-processes/" + SEARCH_PROCESS_ID + "/offers";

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
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID)).thenReturn(List.of(
                new OfferSummaryResponse(OFFER_ID, "Java developer", "Java, Spring Boot, PostgreSQL", "3-5 years",
                        "Madrid", WorkMode.HYBRID, "LinkedIn", "Acme", Instant.parse("2026-01-05T08:00:00Z"),
                        Instant.parse("2026-01-15T10:00:00Z"), new BigDecimal("87.50"), true, CONFIGURATION_ID,
                        "Java Madrid"),
                new OfferSummaryResponse(otherId, "Kotlin developer", "Kotlin", "1-3 years", "Barcelona",
                        WorkMode.REMOTE, "InfoJobs", "Globex", Instant.parse("2026-01-02T08:00:00Z"),
                        Instant.parse("2026-01-10T08:00:00Z"), new BigDecimal("60.00"), false, CONFIGURATION_ID,
                        "Java Madrid")));

        mockMvc.perform(authenticated(get(OFFERS_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        [{"publicId": "3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f", "title": "Java developer",
                          "technologies": "Java, Spring Boot, PostgreSQL", "experience": "3-5 years",
                          "location": "Madrid", "workMode": "HYBRID", "jobPlatform": "LinkedIn",
                          "advertiser": "Acme", "publicationDate": "2026-01-05T08:00:00Z",
                          "receivedAt": "2026-01-15T10:00:00Z", "score": 87.50, "unread": true,
                          "configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                          "configurationName": "Java Madrid"},
                         {"publicId": "1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e", "title": "Kotlin developer",
                          "technologies": "Kotlin", "experience": "1-3 years", "location": "Barcelona",
                          "workMode": "REMOTE", "jobPlatform": "InfoJobs", "advertiser": "Globex",
                          "publicationDate": "2026-01-02T08:00:00Z", "receivedAt": "2026-01-10T08:00:00Z",
                          "score": 60.00, "unread": false,
                          "configurationPublicId": "5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a",
                          "configurationName": "Java Madrid"}]
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void list_noOffers_returns200WithEmptyArray() throws Exception {
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID)).thenReturn(List.of());

        mockMvc.perform(authenticated(get(OFFERS_PATH)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void list_invalidSearchProcessPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/search-processes/not-a-uuid/offers";

        expectError(mockMvc.perform(authenticated(get(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(offerService);
    }

    @Test
    void list_processNotFound_returns404SearchProcessNotFound() throws Exception {
        when(offerService.list(AUTHENTICATED_USER, SEARCH_PROCESS_ID))
                .thenThrow(new SearchProcessForOfferNotFoundException());

        expectError(mockMvc.perform(authenticated(get(OFFERS_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", OFFERS_PATH);
    }

    @Test
    void list_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get(OFFERS_PATH)), OFFERS_PATH);

        verifyNoInteractions(offerService);
    }
}
