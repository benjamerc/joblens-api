package com.joblens.analysis.web.dto.response;

public record AnalysisResultResponse(
        String relevance,
        String applicationTips,
        String cvStrengths,
        String cvGaps,
        String cvSuggestions
) {
}
