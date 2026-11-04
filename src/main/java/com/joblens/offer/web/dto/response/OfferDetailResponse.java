package com.joblens.offer.web.dto.response;

import com.joblens.offer.domain.entity.WorkMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
        boolean unread,
        UUID configurationPublicId,
        String configurationName,
        List<OfferEvaluationResponse> evaluations
) {
}
