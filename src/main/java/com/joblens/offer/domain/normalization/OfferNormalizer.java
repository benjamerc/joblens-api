package com.joblens.offer.domain.normalization;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.exception.LlmClientException;

public interface OfferNormalizer {

    /**
     * Completes the experience and location of the offer through {@link Offer#completeNormalization}.
     *
     * @throws LlmClientException if the call fails or the answer is not valid; the offer is left untouched
     */
    void normalize(Offer offer, NormalizationHints hints);
}
