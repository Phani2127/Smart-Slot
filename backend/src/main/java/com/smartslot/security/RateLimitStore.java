package com.smartslot.security;

/**
 * Abstraction for rate-limit counters so SmartSlot can run with JVM memory on a single
 * instance ({@link InMemoryRateLimitStore}) or shared Redis across multiple backend
 * instances ({@link RedisRateLimitStore}) without touching filters or controllers.
 */
public interface RateLimitStore {

    record CounterResult(long count, long retryAfterMs) {
    }

    /**
     * Atomically increments the counter for {@code key} inside a window of {@code windowMillis}
     * and returns the updated count plus remaining window milliseconds.
     */
    CounterResult increment(String key, long windowMillis);

    /** Clears counters (used by isolated tests). */
    void reset();
}
