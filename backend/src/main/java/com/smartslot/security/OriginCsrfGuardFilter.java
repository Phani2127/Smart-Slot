package com.smartslot.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartslot.config.AppProperties;
import com.smartslot.exception.ApiError;
import com.smartslot.staffportal.controller.StaffPortalController;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.PatternMatchUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Set;

/**
 * Defense-in-depth CSRF protection for HttpOnly cookie-authenticated REST APIs.
 *
 * <p>For state-changing HTTP methods ({@code POST}, {@code PUT}, {@code PATCH}, {@code DELETE})
 * that carry an auth cookie and do NOT authenticate via {@code Authorization: Bearer}, this filter
 * verifies that the request's {@code Origin} (or fallback {@code Referer} origin) matches either
 * the request's own origin or an explicitly configured {@code app.cors.allowed-origins} pattern.
 *
 * <p>Non-browser CLI/Swagger clients using Bearer headers or sending no cookies are unaffected.
 */
@Component
public class OriginCsrfGuardFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(OriginCsrfGuardFilter.class);
    private static final Set<String> UNSAFE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final AppProperties properties;
    private final ObjectMapper objectMapper;

    public OriginCsrfGuardFilter(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        if (!UNSAFE_METHODS.contains(request.getMethod().toUpperCase())) {
            filterChain.doFilter(request, response);
            return;
        }

        // Requests using explicit Authorization: Bearer header are not vulnerable to cookie CSRF
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Only guard requests that actually attach a SmartSlot session cookie
        if (!hasAnyAuthCookie(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String originHeader = request.getHeader(HttpHeaders.ORIGIN);
        String sourceOrigin = (originHeader != null && !originHeader.isBlank())
                ? originHeader.trim()
                : extractOriginFromReferer(request.getHeader(HttpHeaders.REFERER));

        if (sourceOrigin == null || !isAllowedOrigin(sourceOrigin, request)) {
            log.warn("Blocked potential CSRF request: {} {} origin={}",
                    request.getMethod(), request.getRequestURI(), sourceOrigin);
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiError error = ApiError.of(
                    HttpStatus.FORBIDDEN.value(),
                    "Forbidden",
                    "Cross-origin request blocked by CSRF protection",
                    request.getRequestURI()
            );
            objectMapper.writeValue(response.getWriter(), error);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean hasAnyAuthCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return false;
        for (Cookie cookie : cookies) {
            String name = cookie.getName();
            if (AuthCookieService.ACCESS_COOKIE_NAME.equals(name)
                    || AuthCookieService.REFRESH_COOKIE_NAME.equals(name)
                    || StaffPortalController.STAFF_COOKIE_NAME.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private String extractOriginFromReferer(String referer) {
        if (referer == null || referer.isBlank()) return null;
        try {
            URI uri = URI.create(referer.trim());
            if (uri.getScheme() == null || uri.getHost() == null) return null;
            int port = uri.getPort();
            return port > 0
                    ? uri.getScheme() + "://" + uri.getHost() + ":" + port
                    : uri.getScheme() + "://" + uri.getHost();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private boolean isAllowedOrigin(String origin, HttpServletRequest request) {
        if ("null".equalsIgnoreCase(origin)) return false;

        // 1. Check configured CORS allowed origin patterns (supports wildcards like https://*.trycloudflare.com)
        List<String> allowed = properties.cors() != null ? properties.cors().allowedOrigins() : List.of();
        for (String pattern : allowed) {
            if (pattern != null && !pattern.isBlank()
                    && PatternMatchUtils.simpleMatch(pattern.trim(), origin)) {
                return true;
            }
        }

        // 2. Allow exact same origin as the incoming request (e.g. Nginx reverse proxy on same host)
        String reqScheme = request.getScheme();
        String reqHost = request.getServerName();
        int reqPort = request.getServerPort();
        boolean isDefaultPort = ("http".equalsIgnoreCase(reqScheme) && reqPort == 80)
                || ("https".equalsIgnoreCase(reqScheme) && reqPort == 443);
        String sameOrigin = isDefaultPort
                ? reqScheme + "://" + reqHost
                : reqScheme + "://" + reqHost + ":" + reqPort;
        return sameOrigin.equalsIgnoreCase(origin);
    }
}
