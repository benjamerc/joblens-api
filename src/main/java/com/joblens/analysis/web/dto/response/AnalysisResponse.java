package com.joblens.analysis.web.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * One analysis of an offer in a search process: the configuration and the CV it was made with, and its result. It
 * maps one {@link com.joblens.analysis.domain.entity.Analysis}; an offer can have several (history).
 */
public record AnalysisResponse(
        UUID configurationPublicId,
        String configurationName,
        UUID cvPublicId,
        String cvFileName,
        AnalysisResultResponse result,
        Instant analyzedAt
) {
}
