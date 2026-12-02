package com.joblens.offer.domain.service;

import com.joblens.analysis.api.AnalysisApi;
import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.OfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferCleanupServiceTest {

    private static final Instant CUTOFF = Instant.parse("2025-12-02T00:00:00Z");
    private static final int BATCH_SIZE = 3;

    @Mock
    private OfferRepository offerRepository;

    @Mock
    private FavouriteOfferRepository favouriteOfferRepository;

    @Mock
    private SearchProcessOfferRepository searchProcessOfferRepository;

    @Mock
    private AnalysisApi analysisApi;

    private OfferCleanupService offerCleanupService;

    @BeforeEach
    void setUp() {
        offerCleanupService = new OfferCleanupService(offerRepository, favouriteOfferRepository,
                searchProcessOfferRepository, analysisApi);
    }

    // deleteStaleBatch

    // Without ON DELETE CASCADE, the rows that reference an offer must go before it.
    @Test
    void deleteStaleBatch_oldOffers_deletesAnalysesFavouritesEvaluationsThenOffers() {
        List<Long> offerIds = List.of(11L, 12L);
        when(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(BATCH_SIZE))).thenReturn(offerIds);

        offerCleanupService.deleteStaleBatch(CUTOFF, BATCH_SIZE);

        InOrder inOrder = inOrder(analysisApi, favouriteOfferRepository, searchProcessOfferRepository,
                offerRepository);
        inOrder.verify(analysisApi).deleteAllForOffers(offerIds);
        inOrder.verify(favouriteOfferRepository).deleteAllByOfferIds(offerIds);
        inOrder.verify(searchProcessOfferRepository).deleteAllByOfferIds(offerIds);
        inOrder.verify(offerRepository).deleteAllByIds(offerIds);
    }

    @Test
    void deleteStaleBatch_oldOffers_returnsHowManyWereDeleted() {
        when(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(BATCH_SIZE))).thenReturn(List.of(11L, 12L));

        assertThat(offerCleanupService.deleteStaleBatch(CUTOFF, BATCH_SIZE)).isEqualTo(2);
    }

    @Test
    void deleteStaleBatch_noOldOffers_deletesNothingAndReturnsZero() {
        when(offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(CUTOFF, Limit.of(BATCH_SIZE))).thenReturn(List.of());

        assertThat(offerCleanupService.deleteStaleBatch(CUTOFF, BATCH_SIZE)).isZero();

        verify(offerRepository, never()).deleteAllByIds(any());
        verifyNoInteractions(analysisApi, favouriteOfferRepository, searchProcessOfferRepository);
    }
}
