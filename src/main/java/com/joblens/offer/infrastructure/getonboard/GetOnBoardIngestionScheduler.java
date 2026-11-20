package com.joblens.offer.infrastructure.getonboard;

import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodic cycle that ingests every active search process, one after another.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.offer.ingestion", name = "enabled", havingValue = "true")
public class GetOnBoardIngestionScheduler {

    private final SearchProcessApi searchProcessApi;
    private final GetOnBoardIngestionService ingestionService;

    /**
     * A fixed delay counts from the end of the previous cycle, so cycles never overlap.
     */
    @Scheduled(fixedDelayString = "${app.offer.ingestion.interval}",
            initialDelayString = "${app.offer.ingestion.initial-delay}")
    public void runCycle() {
        for (Long searchProcessId : searchProcessApi.findActiveProcessIds()) {
            try {
                IngestionSummary summary = ingestionService.run(searchProcessId);
                log.info("Search process {} ingested: {}", searchProcessId, summary);
            } catch (RuntimeException e) {
                log.error("Ingestion of search process {} failed", searchProcessId, e);
            }
        }
    }
}
