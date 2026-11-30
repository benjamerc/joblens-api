package com.joblens.offer.infrastructure.getonboard;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory, per-user limit on immediate ingestions over a rolling 24-hour window. State is lost on restart and is
 * not shared between instances.
 */
@Component
public class ImmediateIngestionRateLimiter {

    private static final Duration WINDOW = Duration.ofHours(24);

    private final int maxPerWindow;
    private final Clock clock;
    // Each deque is only read or changed inside compute, which locks the user's entry.
    private final Map<Long, Deque<Instant>> attemptsByUserId = new ConcurrentHashMap<>();

    public ImmediateIngestionRateLimiter(ImmediateIngestionLimitProperties properties, Clock clock) {
        this.maxPerWindow = properties.maxPerUserPerDay();
        this.clock = clock;
    }

    /**
     * Records an attempt for the user and returns true, or returns false without recording it if the user already
     * has the maximum in the last 24 hours. Check and record are atomic per user.
     */
    public boolean tryAcquire(long userId) {
        boolean[] acquired = {false};
        attemptsByUserId.compute(userId, (id, attempts) -> {
            // Read under the lock, so each deque stays in time order and the pruning below can stop early.
            Instant now = clock.instant();
            Instant windowStart = now.minus(WINDOW);
            Deque<Instant> recent = attempts == null ? new ArrayDeque<>() : attempts;
            while (!recent.isEmpty() && !recent.peekFirst().isAfter(windowStart)) {
                recent.pollFirst();
            }
            if (recent.size() < maxPerWindow) {
                recent.addLast(now);
                acquired[0] = true;
            }
            return recent;
        });
        return acquired[0];
    }
}
