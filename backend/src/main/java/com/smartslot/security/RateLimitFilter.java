package com.smartslot.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartslot.exception.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight, dependency-free fixed-window rate limiter protecting auth, staff OTP,
 * chatbot, and public token endpoints from brute-force and spam attacks.
 *
 * <p>Uses {@code request.getRemoteAddr()} rather than raw {@code X-Forwarded-For} headers
 * so clients cannot spoof their IP to bypass limits. In production behind a trusted reverse
 * proxy (Nginx / Cloudflare), enable {@code server.forward-headers-strategy=native} and
 * configure trusted proxy CIDRs so {@code getRemoteAddr()} resolves the verified client IP.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private record Rule(String bucket, int maxRequests, long windowMillis) {
    }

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
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RateLimitFilter(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        Rule rule = matchRule(request.getMethod(), request.getRequestURI());
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        long now = clock.instant().toEpochMilli();
        if (counters.size() > CLEANUP_THRESHOLD) {
            cleanupStale(now);
        }

        String clientKey = resolveClientKey(request);
        String mapKey = rule.bucket() + "|" + clientKey;

        WindowCounter counter = counters.compute(mapKey, (k, existing) -> {
            if (existing == null || (now - existing.windowStartMs) >= rule.windowMillis()) {
                WindowCounter fresh = new WindowCounter(now);
                fresh.count.set(1);
                return fresh;
            }
            existing.count.incrementAndGet();
            return existing;
        });

        int current = counter.count.get();
        int remaining = Math.max(0, rule.maxRequests() - current);
        response.setHeader("X-RateLimit-Limit", String.valueOf(rule.maxRequests()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

        if (current > rule.maxRequests()) {
            long retryAfterSeconds = Math.max(1L,
                    (rule.windowMillis() - (now - counter.windowStartMs) + 999L) / 1000L);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiError error = ApiError.of(
                    HttpStatus.TOO_MANY_REQUESTS.value(),
                    "Too Many Requests",
                    "Too many requests. Please wait " + retryAfterSeconds + " seconds and try again.",
                    request.getRequestURI()
            );
            objectMapper.writeValue(response.getWriter(), error);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private Rule matchRule(String method, String uri) {
        if (uri == null || method == null) return null;
        if ("POST".equalsIgnoreCase(method)) {
            if (uri.equals("/api/auth/login")) return new Rule("auth-login", 10, 60_000L);
            if (uri.equals("/api/auth/register")) return new Rule("auth-register", 5, 60_000L);
            if (uri.equals("/api/auth/forgot-password")) return new Rule("auth-forgot", 5, 60_000L);
            if (uri.equals("/api/auth/reset-password")) return new Rule("auth-reset", 5, 60_000L);
            if (uri.startsWith("/api/staff/") && uri.endsWith("/otp/send")) {
                return new Rule("staff-otp-send", 3, 60_000L);
            }
            if (uri.startsWith("/api/staff/") && uri.endsWith("/otp/verify")) {
                return new Rule("staff-otp-verify", 10, 60_000L);
            }
            if (uri.equals("/api/chat") || uri.equals("/api/chat/stream")) {
                return new Rule("chatbot", 15, 60_000L);
            }
        }
        if ("GET".equalsIgnoreCase(method)) {
            if (uri.startsWith("/api/receipts/public/")) return new Rule("public-receipt", 30, 60_000L);
            if (uri.startsWith("/api/check-in/")) return new Rule("public-checkin", 30, 60_000L);
        }
        return null;
    }

    private String resolveClientKey(HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return (ip == null || ip.isBlank()) ? "unknown" : ip.trim();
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

    /** Clears in-memory counters (useful for isolated tests). */
    public void reset() {
        counters.clear();
    }
}
