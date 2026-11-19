package com.joblens.offer.domain.scoring;

import com.joblens.offer.domain.entity.WorkMode;

/**
 * What an offer is scored against. Platform-neutral; the caller builds it from the search configuration.
 *
 * @param jobPosition required; every other field may be null
 */
public record ScoringCriteria(
        String jobPosition,
        String description,
        String technologies,
        String excludedKeywords,
        String experience,
        String location,
        WorkMode workMode
) {
}
