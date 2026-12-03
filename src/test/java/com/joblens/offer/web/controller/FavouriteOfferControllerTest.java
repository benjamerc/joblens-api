package com.joblens.offer.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.service.FavouriteOfferService;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.util.UUID;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.TestAuth.ACCESS_TOKEN;
import static com.joblens.support.TestAuth.AUTHENTICATED_USER;
import static com.joblens.support.TestAuth.authenticated;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FavouriteOfferController.class)
@ImportWebSecurity
class FavouriteOfferControllerTest {

    private static final UUID SEARCH_PROCESS_ID = UUID.fromString("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
    private static final UUID OFFER_ID = UUID.fromString("3c4d5e6f-7a8b-4c9d-8e0f-1a2b3c4d5e6f");
    private static final String FAVOURITE_PATH =
            "/api/v1/search-processes/" + SEARCH_PROCESS_ID + "/offers/" + OFFER_ID + "/favourite";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FavouriteOfferService favouriteOfferService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @BeforeEach
    void setUp() {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
    }

    // add

    @Test
    void add_ownProcessAndOffer_returns204AndAddsFavourite() throws Exception {
        mockMvc.perform(authenticated(put(FAVOURITE_PATH)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(favouriteOfferService).add(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID);
    }

    @Test
    void add_invalidOfferPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/" + SEARCH_PROCESS_ID + "/offers/not-a-uuid/favourite";

        expectError(mockMvc.perform(authenticated(put(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(favouriteOfferService);
    }

    @Test
    void add_processNotFound_returns404SearchProcessNotFound() throws Exception {
        doThrow(new SearchProcessForOfferNotFoundException())
                .when(favouriteOfferService).add(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID);

        expectError(mockMvc.perform(authenticated(put(FAVOURITE_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", FAVOURITE_PATH);
    }

    // Also covers an offer not evaluated in this process: the service reports both cases with the same exception.
    @Test
    void add_offerNotFound_returns404OfferNotFound() throws Exception {
        doThrow(new OfferNotFoundException())
                .when(favouriteOfferService).add(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID);

        expectError(mockMvc.perform(authenticated(put(FAVOURITE_PATH))), 404,
                "OFFER_NOT_FOUND", "Offer not found", FAVOURITE_PATH);
    }

    @Test
    void add_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(put(FAVOURITE_PATH)), FAVOURITE_PATH);

        verifyNoInteractions(favouriteOfferService);
    }

    // remove

    @Test
    void remove_ownProcessAndOffer_returns204AndRemovesFavourite() throws Exception {
        mockMvc.perform(authenticated(delete(FAVOURITE_PATH)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(favouriteOfferService).remove(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID);
    }

    @Test
    void remove_invalidOfferPublicId_returns400InvalidRequestParameter() throws Exception {
        String path = "/api/v1/search-processes/" + SEARCH_PROCESS_ID + "/offers/not-a-uuid/favourite";

        expectError(mockMvc.perform(authenticated(delete(path))), 400,
                "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", path);

        verifyNoInteractions(favouriteOfferService);
    }

    @Test
    void remove_processNotFound_returns404SearchProcessNotFound() throws Exception {
        doThrow(new SearchProcessForOfferNotFoundException())
                .when(favouriteOfferService).remove(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID);

        expectError(mockMvc.perform(authenticated(delete(FAVOURITE_PATH))), 404,
                "SEARCH_PROCESS_NOT_FOUND", "Search process not found", FAVOURITE_PATH);
    }

    // Also covers an offer not evaluated in this process: the service reports both cases with the same exception.
    @Test
    void remove_offerNotFound_returns404OfferNotFound() throws Exception {
        doThrow(new OfferNotFoundException())
                .when(favouriteOfferService).remove(AUTHENTICATED_USER, SEARCH_PROCESS_ID, OFFER_ID);

        expectError(mockMvc.perform(authenticated(delete(FAVOURITE_PATH))), 404,
                "OFFER_NOT_FOUND", "Offer not found", FAVOURITE_PATH);
    }

    @Test
    void remove_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(delete(FAVOURITE_PATH)), FAVOURITE_PATH);

        verifyNoInteractions(favouriteOfferService);
    }
}
