package com.joblens.offer.infrastructure.getonboard;

import com.joblens.searchprocess.api.SearchProcessActivated;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Ingests a search process as soon as it gets its first configuration, in the background, so the user's
 * request does not wait for Get on Board or the LLM.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.offer.ingestion", name = "enabled", havingValue = "true")
public class GetOnBoardIngestionListener {

    private final GetOnBoardIngestionService ingestionService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSearchProcessActivated(SearchProcessActivated event) {
        try {
            IngestionSummary summary = ingestionService.runImmediate(event.searchProcessId(), event.userId());
            log.info("Search process {} ingested after its first configuration: {}", event.searchProcessId(),
                    summary);
        } catch (RuntimeException e) {
            log.error("Ingestion of search process {} after its first configuration failed",
                    event.searchProcessId(), e);
        }
    }
}
