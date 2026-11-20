package com.joblens.offer.infrastructure.getonboard;

/**
 * @param fetched   jobs returned by Get on Board
 * @param evaluated offers scored and saved for the process
 * @param skipped   offers without a publication date or already evaluated by the process, under any configuration
 * @param failed    offers whose normalization or scoring failed
 */
public record IngestionSummary(int fetched, int evaluated, int skipped, int failed) {
}
