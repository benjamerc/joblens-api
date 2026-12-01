package com.joblens.offer.domain.service;

import com.joblens.offer.api.OfferData;
import com.joblens.offer.api.OfferWorkMode;
import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.OfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferApiServiceTest {

    private static final long SEARCH_PROCESS_ID = 7L;

    @Mock
    private FavouriteOfferRepository favouriteOfferRepository;

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    @Mock
    private OfferRepository offerRepository;

    private OfferApiService offerApiService;

    @BeforeEach
    void setUp() {
        offerApiService = new OfferApiService(favouriteOfferRepository, searchProcessOfferRepository,
                offerRepository);
    }

    // deleteAllForSearchProcesses

    @Test
    void deleteAllForSearchProcesses_searchProcessIds_deletesTheirFavouritesAndEvaluatedOffers() {
        List<Long> searchProcessIds = List.of(SEARCH_PROCESS_ID, 8L);

        offerApiService.deleteAllForSearchProcesses(searchProcessIds);

        verify(favouriteOfferRepository).deleteAllBySearchProcessIds(searchProcessIds);
        verify(searchProcessOfferRepository).deleteAllBySearchProcessIds(searchProcessIds);
    }

    // findEvaluatedOffer

    @Test
    void findEvaluatedOffer_evaluatedOffer_returnsItsDataAndInternalId() {
        UUID offerPublicId = UUID.randomUUID();
        Offer offer = new Offer("Java developer", "Build REST APIs", "https://jobs.example.com/1", "Java, Spring Boot",
                "3-5 years", "Madrid", WorkMode.HYBRID, "Get on Board", "Acme", Instant.parse("2026-01-05T08:00:00Z"));
        ReflectionTestUtils.setField(offer, "id", 11L);
        when(offerRepository.findEvaluatedBySearchProcessIdAndPublicId(SEARCH_PROCESS_ID, offerPublicId))
                .thenReturn(Optional.of(offer));

        assertThat(offerApiService.findEvaluatedOffer(SEARCH_PROCESS_ID, offerPublicId)).contains(new OfferData(
                11L, "Java developer", "Build REST APIs", "Java, Spring Boot", "3-5 years", "Madrid",
                OfferWorkMode.HYBRID, "Acme"));
    }

    @ParameterizedTest
    @EnumSource(WorkMode.class)
    void findEvaluatedOffer_anyWorkMode_mapsItToTheSameApiValue(WorkMode workMode) {
        UUID offerPublicId = UUID.randomUUID();
        Offer offer = new Offer("Java developer", "Description", "https://jobs.example.com/1", "Java", null, null,
                workMode, "Get on Board", "Acme", Instant.parse("2026-01-05T08:00:00Z"));
        when(offerRepository.findEvaluatedBySearchProcessIdAndPublicId(SEARCH_PROCESS_ID, offerPublicId))
                .thenReturn(Optional.of(offer));

        assertThat(offerApiService.findEvaluatedOffer(SEARCH_PROCESS_ID, offerPublicId))
                .map(OfferData::workMode)
                .contains(OfferWorkMode.valueOf(workMode.name()));
    }

    @Test
    void findEvaluatedOffer_offerNotEvaluatedInProcess_returnsEmpty() {
        UUID offerPublicId = UUID.randomUUID();
        when(offerRepository.findEvaluatedBySearchProcessIdAndPublicId(SEARCH_PROCESS_ID, offerPublicId))
                .thenReturn(Optional.empty());

        assertThat(offerApiService.findEvaluatedOffer(SEARCH_PROCESS_ID, offerPublicId)).isEmpty();
    }
}
