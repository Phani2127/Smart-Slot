package com.smartslot.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Single-instance in-memory {@link RateLimitStore} backed by {@link ConcurrentHashMap}.
 * Default when {@code app.rate-limit.store=memory} (or omitted).
 */
@Component
@ConditionalOnProperty(name = "app.rate-limit.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryRateLimitStore implements RateLimitStore {

    private static final class WindowCounter {
        volatile long windowStartMs;
        final AtomicInteger count = new AtomicInteger(0);

        WindowCounter(long windowStartMs) {
            this.windowStartMs = windowStartMs;
        }
    }

    private static final int CLEANUP_THRESHOLD = 2000;
    private static final long STALE_AFTER_MS = 5 * 60 * 1000L;

    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryRateLimitStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public CounterResult increment(String key, long windowMillis) {
        long now = clock.instant().toEpochMilli();
        if (counters.size() > CLEANUP_THRESHOLD) {
            cleanupStale(now);
        }

        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || (now - existing.windowStartMs) >= windowMillis) {
                WindowCounter fresh = new WindowCounter(now);
                fresh.count.set(1);
                return fresh;
            }
            existing.count.incrementAndGet();
            return existing;
        });

        long elapsed = now - counter.windowStartMs;
        long remainingMs = Math.max(0L, windowMillis - elapsed);
        return new CounterResult(counter.count.get(), remainingMs);
    }

    @Override
    public void reset() {
        counters.clear();
    }

    private void cleanupStale(long now) {
        Iterator<Map.Entry<String, WindowCounter>> it = counters.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, WindowCounter> entry = it.next();
            if ((now - entry.getValue().windowStartMs) > STALE_AFTER_MS) {
                it.remove();
            }
        }
    }
}
