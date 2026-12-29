package com.smartslot.security;

import com.smartslot.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * Issues, reads, and clears HttpOnly authentication cookies so browser JavaScript
 * cannot access raw JWT access or refresh tokens (mitigating XSS token theft).
 */
@Service
public class AuthCookieService {

    public static final String ACCESS_COOKIE_NAME = "smartslot_access_token";
    public static final String REFRESH_COOKIE_NAME = "smartslot_refresh_token";
    private static final String ACCESS_COOKIE_PATH = "/";
    private static final String REFRESH_COOKIE_PATH = "/api/auth";

    private final AppProperties properties;

    public AuthCookieService(AppProperties properties) {
        this.properties = properties;
    }

    public void addAuthCookies(HttpServletResponse response,
                               String accessToken,
                               long accessTokenExpirySeconds,
                               String refreshToken) {
        long refreshDays = resolveRefreshTokenDays();
        boolean secure = isSecure();
        String sameSite = resolveSameSite();

        ResponseCookie accessCookie = ResponseCookie.from(ACCESS_COOKIE_NAME, accessToken)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(ACCESS_COOKIE_PATH)
                .maxAge(Duration.ofSeconds(Math.max(accessTokenExpirySeconds, 60)))
                .build();

        ResponseCookie refreshCookie = ResponseCookie.from(REFRESH_COOKIE_NAME, refreshToken)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ofDays(refreshDays))
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    public void clearAuthCookies(HttpServletResponse response) {
        boolean secure = isSecure();
        String sameSite = resolveSameSite();

        ResponseCookie clearedAccess = ResponseCookie.from(ACCESS_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(ACCESS_COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .build();

        ResponseCookie clearedRefresh = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, clearedAccess.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, clearedRefresh.toString());
    }

    public Optional<String> extractAccessToken(HttpServletRequest request) {
        return extractCookie(request, ACCESS_COOKIE_NAME);
    }

    public Optional<String> extractRefreshToken(HttpServletRequest request) {
        return extractCookie(request, REFRESH_COOKIE_NAME);
    }

    private Optional<String> extractCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null || cookies.length == 0) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return Optional.of(cookie.getValue().trim());
            }
        }
        return Optional.empty();
    }

    private boolean isSecure() {
        AppProperties.Jwt jwt = properties.jwt();
        return jwt != null && Boolean.TRUE.equals(jwt.cookieSecure());
    }

    private String resolveSameSite() {
        AppProperties.Jwt jwt = properties.jwt();
        if (jwt != null && jwt.cookieSameSite() != null && !jwt.cookieSameSite().isBlank()) {
            return jwt.cookieSameSite().trim();
        }
        return "Lax";
    }

    private long resolveRefreshTokenDays() {
        AppProperties.Jwt jwt = properties.jwt();
        return (jwt != null && jwt.refreshTokenDays() > 0) ? jwt.refreshTokenDays() : 7;
    }
}
