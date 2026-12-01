package com.joblens.analysis.domain.entity;

/**
 * The content of an analysis, stored as JSON in {@code analysis.result}.
 */
public record AnalysisResult(
        String relevance,
        String applicationTips,
        String cvStrengths,
        String cvGaps,
        String cvSuggestions) {
}
