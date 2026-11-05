package com.joblens.offer.web.dto.response;

import com.joblens.offer.domain.entity.WorkMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Summary of the relation between an offer and a search process, not of the offer alone: the offer
 * data plus its current evaluation in that process (score, read state, configuration used).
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
        boolean unread,
        UUID configurationPublicId,
        String configurationName
) {
}
