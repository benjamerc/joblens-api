package com.joblens.offer.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.offer.domain.entity.FavouriteOffer;
import com.joblens.offer.domain.entity.FavouriteOfferId;
import com.joblens.offer.domain.exception.OfferNotFoundException;
import com.joblens.offer.domain.exception.SearchProcessForOfferNotFoundException;
import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import com.joblens.searchprocess.api.SearchProcessApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FavouriteOfferServiceTest {

    private static final long USER_ID = 42L;
    private static final long SEARCH_PROCESS_ID = 7L;
    private static final long OFFER_ID = 11L;
    private static final AuthenticatedUser AUTHENTICATED_USER = new AuthenticatedUser(USER_ID, UUID.randomUUID());
    private static final UUID SEARCH_PROCESS_PUBLIC_ID = UUID.randomUUID();
    private static final UUID OFFER_PUBLIC_ID = UUID.randomUUID();
    private static final FavouriteOfferId FAVOURITE_ID = new FavouriteOfferId(SEARCH_PROCESS_ID, OFFER_ID);

    @Mock
    private FavouriteOfferRepository favouriteOfferRepository;

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    @Mock
    private SearchProcessApi searchProcessApi;

    private FavouriteOfferService favouriteOfferService;

    @BeforeEach
    void setUp() {
        favouriteOfferService = new FavouriteOfferService(favouriteOfferRepository, searchProcessOfferRepository,
                searchProcessApi);
    }

    // add

    @Test
    void add_offerNotFavourite_savesFavouriteForProcessAndOffer() {
        givenOwnProcess();
        givenEvaluatedOffer();
        when(favouriteOfferRepository.existsById(FAVOURITE_ID)).thenReturn(false);

        favouriteOfferService.add(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID);

        ArgumentCaptor<FavouriteOffer> captor = ArgumentCaptor.forClass(FavouriteOffer.class);
        verify(favouriteOfferRepository).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(FAVOURITE_ID);
    }

    @Test
    void add_offerAlreadyFavourite_doesNotSave() {
        givenOwnProcess();
        givenEvaluatedOffer();
        when(favouriteOfferRepository.existsById(FAVOURITE_ID)).thenReturn(true);

        favouriteOfferService.add(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID);

        verify(favouriteOfferRepository, never()).save(any());
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void add_processNotFoundForUser_throwsSearchProcessForOfferNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> favouriteOfferService.add(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                OFFER_PUBLIC_ID))
                .isInstanceOf(SearchProcessForOfferNotFoundException.class);
        verifyNoInteractions(searchProcessOfferRepository, favouriteOfferRepository);
    }

    // Also covers an offer evaluated only in another process: the lookup is scoped to the search process's id.
    @Test
    void add_offerNotEvaluatedInProcess_throwsOfferNotFoundException() {
        givenOwnProcess();
        givenOfferNotEvaluated();

        assertThatThrownBy(() -> favouriteOfferService.add(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                OFFER_PUBLIC_ID))
                .isInstanceOf(OfferNotFoundException.class);
        verifyNoInteractions(favouriteOfferRepository);
    }

    // remove

    // deleteById ignores a missing row, so removing an offer that is not favourite also succeeds.
    @Test
    void remove_evaluatedOffer_deletesFavouriteForProcessAndOffer() {
        givenOwnProcess();
        givenEvaluatedOffer();

        favouriteOfferService.remove(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID);

        verify(favouriteOfferRepository).deleteById(FAVOURITE_ID);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void remove_processNotFoundForUser_throwsSearchProcessForOfferNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> favouriteOfferService.remove(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                OFFER_PUBLIC_ID))
                .isInstanceOf(SearchProcessForOfferNotFoundException.class);
        verifyNoInteractions(searchProcessOfferRepository, favouriteOfferRepository);
    }

    // Also covers an offer evaluated only in another process: the lookup is scoped to the search process's id.
    @Test
    void remove_offerNotEvaluatedInProcess_throwsOfferNotFoundException() {
        givenOwnProcess();
        givenOfferNotEvaluated();

        assertThatThrownBy(() -> favouriteOfferService.remove(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                OFFER_PUBLIC_ID))
                .isInstanceOf(OfferNotFoundException.class);
        verifyNoInteractions(favouriteOfferRepository);
    }

    private void givenOwnProcess() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.of(SEARCH_PROCESS_ID));
    }

    private void givenProcessNotFound() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.empty());
    }

    private void givenEvaluatedOffer() {
        when(searchProcessOfferRepository.findEvaluatedOfferId(SEARCH_PROCESS_ID, OFFER_PUBLIC_ID))
                .thenReturn(Optional.of(OFFER_ID));
    }

    private void givenOfferNotEvaluated() {
        when(searchProcessOfferRepository.findEvaluatedOfferId(SEARCH_PROCESS_ID, OFFER_PUBLIC_ID))
                .thenReturn(Optional.empty());
    }
}
