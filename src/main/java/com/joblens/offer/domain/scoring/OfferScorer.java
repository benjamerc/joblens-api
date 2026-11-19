package com.joblens.offer.domain.scoring;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.exception.LlmClientException;

public interface OfferScorer {

    /**
     * Scores how well the offer matches the criteria. The offer is not modified.
     *
     * @throws LlmClientException if the call fails or the answer is not valid
     */
    OfferScore score(Offer offer, ScoringCriteria criteria);
}
