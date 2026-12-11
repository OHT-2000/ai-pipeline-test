package com.marketplace.trading.application;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** RULE-106: thirty bids a minute per user, counted in a fixed one-minute window. */
@Component
public class BidRateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final boolean enabled;
    private final int limitPerMinute;
    private final Map<UUID, Deque<Long>> hits = new ConcurrentHashMap<>();

    public BidRateLimiter(@Value("${app.rate-limit.enabled:true}") boolean enabled,
                          @Value("${app.rate-limit.bids-per-minute:30}") int limitPerMinute) {
        this.enabled = enabled;
        this.limitPerMinute = limitPerMinute;
    }

    public boolean tryAcquire(UUID userId) {
        if (!enabled) {
            return true;
        }
        long now = System.currentTimeMillis();
        long windowStart = now - WINDOW.toMillis();
        Deque<Long> window = hits.computeIfAbsent(userId, key -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() < windowStart) {
                window.pollFirst();
            }
            if (window.size() >= limitPerMinute) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }

    public long retryAfterSeconds() {
        return WINDOW.toSeconds();
    }
}
