package com.smartslot.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartslot.exception.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;

/**
 * Lightweight fixed-window rate limiter protecting auth, staff OTP, chatbot, and public
 * token endpoints from brute-force and spam attacks.
 *
 * <p>Delegates counting to {@link RateLimitStore}: uses JVM memory by default
 * ({@code app.rate-limit.store=memory}) or shared Redis ({@code app.rate-limit.store=redis})
 * when running multiple backend instances behind a load balancer.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private record Rule(String bucket, int maxRequests, long windowMillis) {
    }

    private final RateLimitStore store;
    private final ObjectMapper objectMapper;

    @Autowired
    public RateLimitFilter(RateLimitStore store, ObjectMapper objectMapper) {
        this.store = store;
        this.objectMapper = objectMapper;
    }

    /** Convenience constructor for unit tests using in-memory storage. */
    public RateLimitFilter(ObjectMapper objectMapper, Clock clock) {
        this(new InMemoryRateLimitStore(clock), objectMapper);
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

        String key = rule.bucket() + "|" + resolveClientKey(request);
        RateLimitStore.CounterResult result = store.increment(key, rule.windowMillis());

        long remaining = Math.max(0L, rule.maxRequests() - result.count());
        response.setHeader("X-RateLimit-Limit", String.valueOf(rule.maxRequests()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

        if (result.count() > rule.maxRequests()) {
            long retryAfterSeconds = Math.max(1L, (result.retryAfterMs() + 999L) / 1000L);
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
            if (uri.equals("/api/auth/verify-email")) return new Rule("auth-verify-email", 10, 60_000L);
            if (uri.equals("/api/auth/resend-verification-otp")) return new Rule("auth-resend-verify", 3, 60_000L);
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

    /** Clears counters (useful for isolated tests). */
    public void reset() {
        store.reset();
    }
}
