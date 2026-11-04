package com.joblens.offer.web.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OfferEvaluationResponse(
        UUID configurationPublicId,
        String configurationName,
        BigDecimal score,
        Instant evaluatedAt
) {
}
