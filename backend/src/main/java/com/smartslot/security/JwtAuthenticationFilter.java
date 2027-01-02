package com.smartslot.security;

import com.smartslot.auth.repository.RefreshTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.UUID;

/**
 * Validates JWTs read from the HttpOnly access cookie (preferred for browsers) or
 * Authorization Bearer header (fallback for Swagger/CLI/automated clients), and reloads
 * user status from PostgreSQL so blocked/inactive accounts are denied immediately.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final AuthCookieService authCookieService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    public JwtAuthenticationFilter(JwtService jwtService,
                                   CustomUserDetailsService userDetailsService,
                                   AuthCookieService authCookieService,
                                   RefreshTokenRepository refreshTokenRepository,
                                   Clock clock) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.authCookieService = authCookieService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        var cookieToken = authCookieService.extractAccessToken(request);
        boolean fromCookie = cookieToken.isPresent();
        String token = cookieToken.orElseGet(() -> {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith(BEARER_PREFIX)) {
                return header.substring(BEARER_PREFIX.length()).trim();
            }
            return null;
        });
        if (token == null || token.isEmpty() || SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Claims claims = jwtService.parseAndValidate(token);
            UUID userId = UUID.fromString(claims.getSubject());
            UUID sessionId = jwtService.extractSessionId(claims);
            // Browser cookie JWTs MUST carry a valid active session ID (sid) so revocation cannot be bypassed
            if (fromCookie && sessionId == null) {
                log.debug("Rejected cookie JWT missing required sid claim (user {})", userId);
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }
            if (sessionId != null && !refreshTokenRepository.existsByIdAndRevokedAtIsNullAndExpiresAtAfter(
                    sessionId, clock.instant())) {
                log.debug("Rejected JWT for revoked/expired session {} (user {})", sessionId, userId);
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }
            UserPrincipal principal = userDetailsService.loadUserById(userId);
            if (principal.isEnabled() && principal.isAccountNonLocked()) {
                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        principal.getAuthorities()
                );
                auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(auth);
            } else {
                log.debug("Rejected JWT for blocked/inactive user {}", userId);
            }
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
            log.debug("Invalid JWT ignored: {}", ex.getMessage());
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}
