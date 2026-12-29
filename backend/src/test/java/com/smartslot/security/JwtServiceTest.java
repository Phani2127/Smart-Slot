package com.smartslot.security;

import com.smartslot.config.AppProperties;
import com.smartslot.user.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "dGVzdC1qd3Qtc2VjcmV0LWtleS1mb3Itc21hcnRzbG90LXVuaXQtdGVzdHMtMjAyNi1zZWN1cmU=";
    private static final Instant FIXED_NOW = Instant.parse("2026-12-23T05:00:00Z");

    private JwtService buildService(Clock clock, long ttlMinutes) {
        AppProperties props = new AppProperties(
                "http://localhost:5173",
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Jwt("smartslot-api", SECRET, ttlMinutes, 7),
                new AppProperties.PasswordReset(30, "no-reply@smartslot.local"),
                new AppProperties.AdminSeed(false, "", "", "")
        );
        return new JwtService(props, clock);
    }

    @Test
    void generatesAndValidatesAccessTokenClaims() {
        Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        JwtService jwtService = buildService(clock, 15);
        UUID userId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "ananya@smartslot.local", Role.CUSTOMER);
        Claims claims = jwtService.parseAndValidate(token);

        assertTrue(jwtService.isValid(token));
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals("ananya@smartslot.local", claims.get("email", String.class));
        assertEquals("CUSTOMER", claims.get("role", String.class));
        assertEquals("smartslot-api", claims.getIssuer());
        assertEquals(900L, jwtService.getAccessTokenExpirySeconds());
    }

    @Test
    void rejectsExpiredAccessToken() {
        Clock issuedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        JwtService issuer = buildService(issuedClock, 15);
        String token = issuer.generateAccessToken(UUID.randomUUID(), "user@smartslot.local", Role.SHOP_OWNER);

        Clock laterClock = Clock.fixed(FIXED_NOW.plusSeconds(16 * 60), ZoneOffset.UTC);
        JwtService verifier = buildService(laterClock, 15);

        assertFalse(verifier.isValid(token));
        assertThrows(ExpiredJwtException.class, () -> verifier.parseAndValidate(token));
    }

    @Test
    void rejectsTamperedSignature() {
        Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        JwtService jwtService = buildService(clock, 15);
        String token = jwtService.generateAccessToken(UUID.randomUUID(), "user@smartslot.local", Role.CUSTOMER);
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("aa") ? "bb" : "aa");

        assertFalse(jwtService.isValid(tampered));
        assertThrows(SignatureException.class, () -> jwtService.parseAndValidate(tampered));
    }
}
