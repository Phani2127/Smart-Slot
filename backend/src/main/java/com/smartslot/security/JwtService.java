package com.smartslot.security;

import com.smartslot.config.AppProperties;
import com.smartslot.user.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_SESSION_ID = "sid";

    private final SecretKey signingKey;
    private final String issuer;
    private final long accessTokenMinutes;
    private final Clock clock;

    public JwtService(AppProperties properties, Clock clock) {
        AppProperties.Jwt jwtProps = properties.jwt();
        if (jwtProps == null || jwtProps.secret() == null || jwtProps.secret().isBlank()) {
            throw new IllegalStateException("app.jwt.secret must be configured");
        }
        this.signingKey = buildSigningKey(jwtProps.secret());
        this.issuer = jwtProps.issuer() == null || jwtProps.issuer().isBlank() ? "smartslot-api" : jwtProps.issuer();
        this.accessTokenMinutes = jwtProps.accessTokenMinutes() > 0 ? jwtProps.accessTokenMinutes() : 15;
        this.clock = clock;
    }

    public String generateAccessToken(UUID userId, String email, Role role) {
        return generateAccessToken(userId, email, role, null);
    }

    public String generateAccessToken(UUID userId, String email, Role role, UUID sessionId) {
        Instant now = clock.instant();
        Instant expiry = now.plus(accessTokenMinutes, ChronoUnit.MINUTES);

        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(userId.toString())
                .claim(CLAIM_EMAIL, email)
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry));
        if (sessionId != null) {
            builder.claim(CLAIM_SESSION_ID, sessionId.toString());
        }
        return builder.signWith(signingKey).compact();
    }

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isValid(String token) {
        try {
            parseAndValidate(token);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public UUID extractUserId(String token) {
        return UUID.fromString(parseAndValidate(token).getSubject());
    }

    public UUID extractSessionId(Claims claims) {
        String raw = claims.get(CLAIM_SESSION_ID, String.class);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return UUID.fromString(raw);
    }

    public long getAccessTokenExpirySeconds() {
        return accessTokenMinutes * 60L;
    }

    private SecretKey buildSigningKey(String rawSecret) {
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(rawSecret);
            if (keyBytes.length < 32) {
                keyBytes = rawSecret.getBytes(StandardCharsets.UTF_8);
            }
        } catch (DecodingException | IllegalArgumentException ex) {
            keyBytes = rawSecret.getBytes(StandardCharsets.UTF_8);
        }
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 256 bits (32 bytes)");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
