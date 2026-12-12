package com.marketplace.inquiry.application;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** RULE-106: twenty messages an hour per participant in a thread. */
@Component
public class MessageRateLimiter {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final boolean enabled;
    private final int limitPerHour;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public MessageRateLimiter(@Value("${app.rate-limit.enabled:true}") boolean enabled,
                              @Value("${app.rate-limit.messages-per-hour:20}") int limitPerHour) {
        this.enabled = enabled;
        this.limitPerHour = limitPerHour;
    }

    public boolean tryAcquire(UUID threadId, UUID senderId) {
        if (!enabled) {
            return true;
        }
        long now = System.currentTimeMillis();
        long windowStart = now - WINDOW.toMillis();
        Deque<Long> window = hits.computeIfAbsent(threadId + ":" + senderId, key -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() < windowStart) {
                window.pollFirst();
            }
            if (window.size() >= limitPerHour) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }
}
