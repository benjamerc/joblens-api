package com.joblens.offer.infrastructure.cleanup;

import com.joblens.offer.domain.service.OfferCleanupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferCleanupSchedulerTest {

    private static final Instant NOW = Instant.parse("2026-12-02T04:00:00Z");
    private static final Duration RETENTION = Duration.ofDays(365);
    private static final Instant CUTOFF = Instant.parse("2025-12-02T04:00:00Z");
    private static final int BATCH_SIZE = 2;

    @Mock
    private OfferCleanupService cleanupService;

    private OfferCleanupScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new OfferCleanupScheduler(cleanupService,
                new OfferCleanupProperties(true, "0 0 4 * * *", RETENTION, BATCH_SIZE),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void runCleanup_fullBatchesThenPartialBatch_deletesBatchesWithTheRetentionCutoffUntilOneIsNotFull() {
        when(cleanupService.deleteStaleBatch(any(), anyInt())).thenReturn(2, 2, 1);

        scheduler.runCleanup();

        verify(cleanupService, times(3)).deleteStaleBatch(CUTOFF, BATCH_SIZE);
    }

    // The last full batch may have taken the last offers: one more, empty batch confirms it.
    @Test
    void runCleanup_lastBatchFull_runsOneMoreBatch() {
        when(cleanupService.deleteStaleBatch(any(), anyInt())).thenReturn(2, 0);

        scheduler.runCleanup();

        verify(cleanupService, times(2)).deleteStaleBatch(CUTOFF, BATCH_SIZE);
    }

    @Test
    void runCleanup_nothingToDelete_runsOneBatch() {
        when(cleanupService.deleteStaleBatch(any(), anyInt())).thenReturn(0);

        scheduler.runCleanup();

        verify(cleanupService).deleteStaleBatch(CUTOFF, BATCH_SIZE);
    }

    // The exception does not reach the scheduler thread; the next run deletes what is left.
    @Test
    void runCleanup_secondBatchFails_stopsTheRunWithoutThrowing() {
        when(cleanupService.deleteStaleBatch(any(), anyInt()))
                .thenReturn(2)
                .thenThrow(new DataAccessResourceFailureException("Database unavailable"));

        scheduler.runCleanup();

        verify(cleanupService, times(2)).deleteStaleBatch(CUTOFF, BATCH_SIZE);
    }
}
