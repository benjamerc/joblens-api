package com.joblens.offer.domain.normalization;

import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.domain.entity.Offer;

public interface OfferNormalizer {

    /**
     * Completes the experience and location of the offer through {@link Offer#completeNormalization}.
     *
     * @throws LlmClientException if the call fails or the answer is not valid; the offer is left untouched
     */
    void normalize(Offer offer, NormalizationHints hints);
}
