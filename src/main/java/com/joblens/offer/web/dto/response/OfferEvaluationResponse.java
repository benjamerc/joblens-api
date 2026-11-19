package com.joblens.offer.web.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One evaluation of an offer in a search process: the score it got, its justification and the configuration it was
 * evaluated with. It maps one {@link com.joblens.offer.domain.entity.SearchProcessOffer}; an offer can have several (history).
 */
public record OfferEvaluationResponse(
        UUID configurationPublicId,
        String configurationName,
        BigDecimal score,
        String justification,
        Instant evaluatedAt
) {
}
