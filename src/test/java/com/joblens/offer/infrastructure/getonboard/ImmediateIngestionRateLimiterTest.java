package com.joblens.offer.infrastructure.getonboard;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImmediateIngestionRateLimiterTest {

    private static final int LIMIT = 2;
    private static final long USER_ID = 42L;
    private static final long OTHER_USER_ID = 43L;
    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");
    private static final Duration WINDOW = Duration.ofHours(24);

    @Mock
    private Clock clock;

    private ImmediateIngestionRateLimiter limiter;

    @BeforeEach
    void setUp() {
        limiter = new ImmediateIngestionRateLimiter(new ImmediateIngestionLimitProperties(LIMIT), clock);
    }

    @Test
    void tryAcquire_underLimit_returnsTrue() {
        givenTime(NOW);

        assertThat(acquireTimes(USER_ID, LIMIT)).containsOnly(true);
    }

    @Test
    void tryAcquire_atLimit_returnsFalse() {
        givenTime(NOW);
        acquireTimes(USER_ID, LIMIT);

        assertThat(limiter.tryAcquire(USER_ID)).isFalse();
    }

    @Test
    void tryAcquire_oldestAttemptJustUnder24HoursOld_returnsFalse() {
        givenTime(NOW);
        acquireTimes(USER_ID, LIMIT);
        givenTime(NOW.plus(WINDOW).minusNanos(1));

        assertThat(limiter.tryAcquire(USER_ID)).isFalse();
    }

    @Test
    void tryAcquire_attemptsOlderThan24Hours_allowsNewAttemptsUpToLimit() {
        givenTime(NOW);
        acquireTimes(USER_ID, LIMIT);
        givenTime(NOW.plus(WINDOW));

        assertThat(acquireTimes(USER_ID, LIMIT)).containsOnly(true);
        assertThat(limiter.tryAcquire(USER_ID)).isFalse();
    }

    // A rejected attempt is not recorded, so it does not push back when a slot frees up.
    @Test
    void tryAcquire_rejectedAttempts_doNotDelayExpiry() {
        givenTime(NOW);
        acquireTimes(USER_ID, LIMIT);
        givenTime(NOW.plus(Duration.ofHours(23)));
        limiter.tryAcquire(USER_ID);
        givenTime(NOW.plus(WINDOW));

        assertThat(acquireTimes(USER_ID, LIMIT)).containsOnly(true);
    }

    @Test
    void tryAcquire_otherUserAtLimit_returnsTrue() {
        givenTime(NOW);
        acquireTimes(OTHER_USER_ID, LIMIT);

        assertThat(limiter.tryAcquire(USER_ID)).isTrue();
    }

    // The slow clock widens the gap between check and record, so a non-atomic limiter lets extra attempts through.
    @Test
    void tryAcquire_concurrentAttemptsForSameUser_allowsExactlyLimit() throws Exception {
        when(clock.instant()).thenAnswer(invocation -> {
            Thread.sleep(5);
            return NOW;
        });
        int threads = 32;
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> attempt = () -> {
            start.await();
            return limiter.tryAcquire(USER_ID);
        };
        List<Future<Boolean>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                results.add(executor.submit(attempt));
            }
            start.countDown();
        }

        long allowed = 0;
        for (Future<Boolean> result : results) {
            if (result.get()) {
                allowed++;
            }
        }
        assertThat(allowed).isEqualTo(LIMIT);
    }

    private void givenTime(Instant instant) {
        when(clock.instant()).thenReturn(instant);
    }

    private List<Boolean> acquireTimes(long userId, int times) {
        List<Boolean> results = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            results.add(limiter.tryAcquire(userId));
        }
        return results;
    }
}
