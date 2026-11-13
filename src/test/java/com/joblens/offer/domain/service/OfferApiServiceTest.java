package com.joblens.offer.domain.service;

import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OfferApiServiceTest {

    private static final long SEARCH_PROCESS_ID = 7L;

    @Mock
    private FavouriteOfferRepository favouriteOfferRepository;

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    private OfferApiService offerApiService;

    @BeforeEach
    void setUp() {
        offerApiService = new OfferApiService(favouriteOfferRepository, searchProcessOfferRepository);
    }

    // deleteAllForSearchProcesses

    @Test
    void deleteAllForSearchProcesses_searchProcessIds_deletesTheirFavouritesAndEvaluatedOffers() {
        List<Long> searchProcessIds = List.of(SEARCH_PROCESS_ID, 8L);

        offerApiService.deleteAllForSearchProcesses(searchProcessIds);

        verify(favouriteOfferRepository).deleteAllBySearchProcessIds(searchProcessIds);
        verify(searchProcessOfferRepository).deleteAllBySearchProcessIds(searchProcessIds);
    }
}
