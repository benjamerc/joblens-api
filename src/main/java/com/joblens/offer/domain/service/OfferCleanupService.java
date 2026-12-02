package com.joblens.offer.domain.service;

import com.joblens.analysis.api.AnalysisApi;
import com.joblens.offer.domain.repository.FavouriteOfferRepository;
import com.joblens.offer.domain.repository.OfferRepository;
import com.joblens.offer.domain.repository.SearchProcessOfferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Deletes the offers stored in the database before a cutoff and not evaluated since then, together with everything
 * that references them. There is no ON DELETE CASCADE, so the rows are deleted by hand: the analyses through
 * AnalysisApi, then the favourites, the evaluations (search_process_offer) and the offers.
 */
@Service
@RequiredArgsConstructor
public class OfferCleanupService {

    private final OfferRepository offerRepository;
    private final FavouriteOfferRepository favouriteOfferRepository;
    private final SearchProcessOfferRepository searchProcessOfferRepository;
    private final AnalysisApi analysisApi;

    /**
     * Deletes up to {@code batchSize} stale offers, with their analyses, favourites and evaluations, in one
     * transaction. An offer is stale when it was stored before the cutoff and has no evaluation received on or after
     * the cutoff.
     *
     * @return how many offers were deleted; fewer than {@code batchSize} means none is left
     */
    @Transactional
    public int deleteStaleBatch(Instant cutoff, int batchSize) {
        List<Long> offerIds = offerRepository.findIdsCreatedBeforeWithoutEvaluationsSince(cutoff, Limit.of(batchSize));
        if (offerIds.isEmpty()) {
            return 0;
        }
        analysisApi.deleteAllForOffers(offerIds);
        favouriteOfferRepository.deleteAllByOfferIds(offerIds);
        searchProcessOfferRepository.deleteAllByOfferIds(offerIds);
        offerRepository.deleteAllByIds(offerIds);
        return offerIds.size();
    }
}
