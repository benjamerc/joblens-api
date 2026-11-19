package com.joblens.offer.web.dto.response;

import com.joblens.offer.domain.entity.WorkMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Detail of the relation between an offer and a search process, not of the offer alone: the offer
 * data plus its current evaluation in that process (score, justification and configuration used) and the history
 * of its evaluations, and whether the offer is favourite in that process. It has no read state:
 * getting the detail marks the current evaluation as read.
 */
public record OfferDetailResponse(
        UUID publicId,
        String title,
        String description,
        String url,
        String technologies,
        String experience,
        String location,
        WorkMode workMode,
        String jobPlatform,
        String advertiser,
        Instant publicationDate,
        Instant receivedAt,
        BigDecimal score,
        String justification,
        UUID configurationPublicId,
        String configurationName,
        boolean favourite,
        List<OfferEvaluationResponse> evaluations
) {
}
