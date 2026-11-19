package com.joblens.offer.web.dto.response;

import com.joblens.offer.domain.entity.WorkMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Summary of the relation between an offer and a search process, not of the offer alone: the offer
 * data plus its current evaluation in that process (score, justification, read state,
 * configuration used) and whether the offer is favourite in that process.
 */
public record OfferSummaryResponse(
        UUID publicId,
        String title,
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
        boolean unread,
        UUID configurationPublicId,
        String configurationName,
        boolean favourite
) {
}
