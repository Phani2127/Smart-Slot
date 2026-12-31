package com.smartslot.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

/**
 * Distributed {@link RateLimitStore} backed by Redis so multiple backend instances share
 * the exact same rate-limit counters atomically.
 *
 * <p>Activated when {@code app.rate-limit.store=redis}. Uses an atomic Lua script to execute
 * {@code INCR}, {@code PEXPIRE}, and {@code PTTL} as one indivisible operation (preventing
 * race conditions and keys without expiry). If Redis is temporarily unreachable, falls back
 * gracefully to a local {@link InMemoryRateLimitStore} instead of returning 500 errors.
 */
@Component
@ConditionalOnProperty(name = "app.rate-limit.store", havingValue = "redis")
public class RedisRateLimitStore implements RateLimitStore {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitStore.class);
    static final String KEY_PREFIX = "smartslot:rl:";

    private static final String LUA_INCREMENT_WITH_TTL = """
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
                ttl = tonumber(ARGV[1])
            end
            return {count, ttl}
            """;

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> SCRIPT = new DefaultRedisScript<>(LUA_INCREMENT_WITH_TTL, List.class);

    private final StringRedisTemplate redisTemplate;
    private final InMemoryRateLimitStore fallbackStore;

    public RedisRateLimitStore(StringRedisTemplate redisTemplate, Clock clock) {
        this.redisTemplate = redisTemplate;
        this.fallbackStore = new InMemoryRateLimitStore(clock);
    }

    @Override
    public CounterResult increment(String key, long windowMillis) {
        String redisKey = KEY_PREFIX + key;
        try {
            @SuppressWarnings("unchecked")
            List<Object> result = redisTemplate.execute(SCRIPT, List.of(redisKey), String.valueOf(windowMillis));
            if (result != null && result.size() >= 2) {
                long count = toLong(result.get(0));
                long ttlMs = Math.max(0L, toLong(result.get(1)));
                return new CounterResult(count, ttlMs);
            }
            log.warn("Unexpected Redis rate-limit response for key {}; using local fallback", redisKey);
        } catch (Exception ex) {
            log.warn("Redis unavailable for rate limiting ({}); falling back to in-memory counter", ex.getMessage());
        }
        return fallbackStore.increment(key, windowMillis);
    }

    @Override
    public void reset() {
        fallbackStore.reset();
    }

    private long toLong(Object val) {
        if (val instanceof Number n) return n.longValue();
        return Long.parseLong(String.valueOf(val));
    }
}
