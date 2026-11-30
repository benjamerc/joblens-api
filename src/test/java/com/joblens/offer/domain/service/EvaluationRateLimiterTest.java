package com.joblens.offer.domain.service;

import com.joblens.offer.domain.exception.EvaluationLimitExceededException;
import com.joblens.offer.infrastructure.EvaluationLimitProperties;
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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvaluationRateLimiterTest {

    private static final int LIMIT = 2;
    private static final long USER_ID = 42L;
    private static final long OTHER_USER_ID = 43L;
    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");
    private static final Duration WINDOW = Duration.ofHours(24);

    @Mock
    private Clock clock;

    private EvaluationRateLimiter limiter;

    @BeforeEach
    void setUp() {
        limiter = new EvaluationRateLimiter(new EvaluationLimitProperties(LIMIT), clock);
    }

    @Test
    void acquire_underLimit_doesNotThrow() {
        givenTime(NOW);

        assertThatCode(() -> acquireTimes(USER_ID, LIMIT)).doesNotThrowAnyException();
    }

    @Test
    void acquire_atLimit_throwsEvaluationLimitExceededException() {
        givenTime(NOW);
        acquireTimes(USER_ID, LIMIT);

        assertThatThrownBy(() -> limiter.acquire(USER_ID)).isInstanceOf(EvaluationLimitExceededException.class);
    }

    @Test
    void acquire_oldestAttemptJustUnder24HoursOld_throwsEvaluationLimitExceededException() {
        givenTime(NOW);
        acquireTimes(USER_ID, LIMIT);
        givenTime(NOW.plus(WINDOW).minusNanos(1));

        assertThatThrownBy(() -> limiter.acquire(USER_ID)).isInstanceOf(EvaluationLimitExceededException.class);
    }

    @Test
    void acquire_attemptsOlderThan24Hours_allowsNewAttemptsUpToLimit() {
        givenTime(NOW);
        acquireTimes(USER_ID, LIMIT);
        givenTime(NOW.plus(WINDOW));

        acquireTimes(USER_ID, LIMIT);

        assertThatThrownBy(() -> limiter.acquire(USER_ID)).isInstanceOf(EvaluationLimitExceededException.class);
    }

    // Only the expired attempt frees a slot: the one made an hour later is still inside the window.
    @Test
    void acquire_onlyOldestAttemptExpired_allowsOneMoreAttempt() {
        givenTime(NOW);
        limiter.acquire(USER_ID);
        givenTime(NOW.plus(Duration.ofHours(1)));
        limiter.acquire(USER_ID);
        givenTime(NOW.plus(WINDOW));

        limiter.acquire(USER_ID);

        assertThatThrownBy(() -> limiter.acquire(USER_ID)).isInstanceOf(EvaluationLimitExceededException.class);
    }

    @Test
    void acquire_otherUserAtLimit_doesNotThrow() {
        givenTime(NOW);
        acquireTimes(OTHER_USER_ID, LIMIT);

        assertThatCode(() -> limiter.acquire(USER_ID)).doesNotThrowAnyException();
    }

    // The slow clock widens the gap between check and record, so a non-atomic limiter lets extra attempts through.
    @Test
    void acquire_concurrentAttemptsForSameUser_allowsExactlyLimit() throws Exception {
        when(clock.instant()).thenAnswer(invocation -> {
            Thread.sleep(5);
            return NOW;
        });
        int threads = 32;
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> attempt = () -> {
            start.await();
            try {
                limiter.acquire(USER_ID);
                return true;
            } catch (EvaluationLimitExceededException e) {
                return false;
            }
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

    private void acquireTimes(long userId, int times) {
        for (int i = 0; i < times; i++) {
            limiter.acquire(userId);
        }
    }
}
