package com.smartslot.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartslot.config.AppProperties;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class SecurityHardeningTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void rateLimitFilterBlocksAfterThresholdWith429AndRetryAfter() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-31T12:00:00Z"), ZoneOffset.UTC);
        RateLimitFilter filter = new RateLimitFilter(mapper, clock);

        // Login limit is 10/min per IP
        for (int i = 1; i <= 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.5");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertEquals(200, res.getStatus(), "Request " + i + " should pass");
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr("10.0.0.5");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());
        assertEquals(429, blockedRes.getStatus());
        assertNotNull(blockedRes.getHeader("Retry-After"));
    }

    @Test
    void csrfGuardBlocksCrossOriginCookiePostAndAllowsSameOrBearer() throws Exception {
        AppProperties props = new AppProperties(
                "http://localhost:5173",
                new AppProperties.Cors(List.of("http://localhost:5173", "https://*.trycloudflare.com")),
                new AppProperties.Jwt("smartslot-api", "secret", 15, 7, true, "Lax"),
                null,
                null
        );
        OriginCsrfGuardFilter filter = new OriginCsrfGuardFilter(props, mapper);

        // 1. Cross-origin cookie POST -> 403
        MockHttpServletRequest evil = new MockHttpServletRequest("POST", "/api/appointments");
        evil.setCookies(new Cookie(AuthCookieService.ACCESS_COOKIE_NAME, "jwt-token"));
        evil.addHeader("Origin", "https://evil.example.com");
        MockHttpServletResponse evilRes = new MockHttpServletResponse();
        filter.doFilter(evil, evilRes, new MockFilterChain());
        assertEquals(403, evilRes.getStatus());

        // 2. Allowed CORS origin cookie POST -> 200
        MockHttpServletRequest good = new MockHttpServletRequest("POST", "/api/appointments");
        good.setCookies(new Cookie(AuthCookieService.ACCESS_COOKIE_NAME, "jwt-token"));
        good.addHeader("Origin", "http://localhost:5173");
        MockHttpServletResponse goodRes = new MockHttpServletResponse();
        filter.doFilter(good, goodRes, new MockFilterChain());
        assertEquals(200, goodRes.getStatus());

        // 3. Allowed wildcard tunnel origin cookie POST -> 200
        MockHttpServletRequest tunnel = new MockHttpServletRequest("POST", "/api/appointments");
        tunnel.setCookies(new Cookie(AuthCookieService.ACCESS_COOKIE_NAME, "jwt-token"));
        tunnel.addHeader("Origin", "https://abc-123.trycloudflare.com");
        MockHttpServletResponse tunnelRes = new MockHttpServletResponse();
        filter.doFilter(tunnel, tunnelRes, new MockFilterChain());
        assertEquals(200, tunnelRes.getStatus());

        // 4. Bearer header request without Origin -> 200
        MockHttpServletRequest cli = new MockHttpServletRequest("POST", "/api/appointments");
        cli.addHeader("Authorization", "Bearer abc.def.ghi");
        MockHttpServletResponse cliRes = new MockHttpServletResponse();
        filter.doFilter(cli, cliRes, new MockFilterChain());
        assertEquals(200, cliRes.getStatus());

        // 5. Missing Origin & Referer on cookie POST -> 403
        MockHttpServletRequest noOrigin = new MockHttpServletRequest("POST", "/api/appointments");
        noOrigin.setCookies(new Cookie(AuthCookieService.ACCESS_COOKIE_NAME, "jwt-token"));
        MockHttpServletResponse noOriginRes = new MockHttpServletResponse();
        filter.doFilter(noOrigin, noOriginRes, new MockFilterChain());
        assertEquals(403, noOriginRes.getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisRateLimitStoreUsesSharedLuaResultAndFallsBackWhenRedisIsDown() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-31T12:00:00Z"), ZoneOffset.UTC);
        StringRedisTemplate redisTemplate = Mockito.mock(StringRedisTemplate.class);
        RedisRateLimitStore store = new RedisRateLimitStore(redisTemplate, clock);

        // Simulated shared counter from Redis (instance B sees count=11 from instance A)
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("smartslot:rl:auth-login|10.0.0.9")), eq("60000")))
                .thenReturn(List.of(11L, 42_000L));

        RateLimitStore.CounterResult shared = store.increment("auth-login|10.0.0.9", 60_000L);
        assertEquals(11L, shared.count());
        assertEquals(42_000L, shared.retryAfterMs());

        // Simulated Redis outage -> fails over smoothly to local in-memory counter (no 500 error)
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("smartslot:rl:auth-login|10.0.0.8")), eq("60000")))
                .thenThrow(new RedisConnectionFailureException("Redis down"));

        assertEquals(1L, store.increment("auth-login|10.0.0.8", 60_000L).count());
        assertEquals(2L, store.increment("auth-login|10.0.0.8", 60_000L).count());
    }
}
