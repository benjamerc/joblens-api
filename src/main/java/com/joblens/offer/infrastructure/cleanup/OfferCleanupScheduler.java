package com.joblens.offer.infrastructure.cleanup;

import com.joblens.offer.domain.service.OfferCleanupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * Periodic job that deletes the offers stored longer ago than the retention and not evaluated within it, batch after
 * batch.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.offer.cleanup", name = "enabled", havingValue = "true")
public class OfferCleanupScheduler {

    private final OfferCleanupService cleanupService;
    private final OfferCleanupProperties properties;
    private final Clock clock;

    /**
     * Each batch commits on its own. If one fails, the run stops and the next run deletes what is left.
     */
    @Scheduled(cron = "${app.offer.cleanup.cron}")
    public void runCleanup() {
        Instant cutoff = clock.instant().minus(properties.retention());
        int deleted = 0;
        try {
            int deletedInBatch;
            do {
                deletedInBatch = cleanupService.deleteStaleBatch(cutoff, properties.batchSize());
                deleted += deletedInBatch;
            } while (deletedInBatch == properties.batchSize());
        } catch (RuntimeException e) {
            log.error("Offer cleanup stopped after deleting {} offers stored before {}: a batch failed", deleted,
                    cutoff, e);
            return;
        }
        log.info("Offer cleanup deleted {} offers stored before {}", deleted, cutoff);
    }
}
