package com.smartslot.auth.service;

import com.smartslot.auth.dto.AuthResponse;
import com.smartslot.auth.dto.ForgotPasswordRequest;
import com.smartslot.auth.dto.LoginRequest;
import com.smartslot.auth.dto.RefreshTokenRequest;
import com.smartslot.auth.dto.RegisterRequest;
import com.smartslot.auth.dto.ResetPasswordRequest;
import com.smartslot.auth.entity.PasswordResetToken;
import com.smartslot.auth.entity.RefreshToken;
import com.smartslot.auth.repository.PasswordResetTokenRepository;
import com.smartslot.auth.repository.RefreshTokenRepository;
import com.smartslot.common.util.TokenHashUtil;
import com.smartslot.config.AppProperties;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.UnauthorizedException;
import com.smartslot.notification.service.NotificationSseService;
import com.smartslot.security.JwtService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-23T05:00:00Z");

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private PasswordResetEmailService resetEmailService;
    @Mock
    private NotificationSseService notificationSseService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        AppProperties props = new AppProperties(
                "http://localhost:5173",
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Jwt(
                        "smartslot-api",
                        "dGVzdC1qd3Qtc2VjcmV0LWtleS1mb3Itc21hcnRzbG90LXVuaXQtdGVzdHMtMjAyNi1zZWN1cmU=",
                        15,
                        7
                ),
                new AppProperties.PasswordReset(30, "no-reply@smartslot.local"),
                new AppProperties.AdminSeed(false, "", "", "")
        );
        JwtService jwtService = new JwtService(props, clock);
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                resetEmailService,
                notificationSseService,
                props,
                clock
        );
        org.mockito.Mockito.lenient().when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void registerCustomerCreatesUserAndIssuesTokens() {
        RegisterRequest req = new RegisterRequest("Ananya Rao", "Ananya@SmartSlot.Local", "Pass@1234", "+91 98765 43210", Role.CUSTOMER);
        when(userRepository.existsByEmail("ananya@smartslot.local")).thenReturn(false);
        when(passwordEncoder.encode("Pass@1234")).thenReturn("bcrypt-hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        AuthResponse res = authService.register(req);

        assertEquals("Bearer", res.tokenType());
        assertEquals(900L, res.expiresInSeconds());
        assertNotNull(res.accessToken());
        assertNotNull(res.refreshToken());
        assertEquals("ananya@smartslot.local", res.user().email());
        assertEquals(Role.CUSTOMER, res.user().role());
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void registerRejectsAdminSelfRegistration() {
        RegisterRequest req = new RegisterRequest("Hacker", "hack@smartslot.local", "Pass@1234", null, Role.ADMIN);
        assertThrows(BadRequestException.class, () -> authService.register(req));
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequest req = new RegisterRequest("Ananya", "dup@smartslot.local", "Pass@1234", null, Role.SHOP_OWNER);
        when(userRepository.existsByEmail("dup@smartslot.local")).thenReturn(true);
        assertThrows(ConflictException.class, () -> authService.register(req));
    }

    @Test
    void loginRejectsBlockedAccount() {
        User blocked = new User("blocked@smartslot.local", "hash", "Blocked User", null, Role.CUSTOMER);
        blocked.setId(UUID.randomUUID());
        blocked.setBlocked(true);

        UserPrincipal principal = UserPrincipal.from(blocked);
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(userRepository.findById(blocked.getId())).thenReturn(Optional.of(blocked));

        assertThrows(ForbiddenException.class,
                () -> authService.login(new LoginRequest("blocked@smartslot.local", "Pass@1234")));
    }

    @Test
    void refreshRotatesTokenAndRevokesOldToken() {
        User user = new User("owner@smartslot.local", "hash", "Shop Owner", null, Role.SHOP_OWNER);
        user.setId(UUID.randomUUID());

        String rawOld = "old-raw-token";
        RefreshToken stored = new RefreshToken(user, TokenHashUtil.sha256Hex(rawOld), NOW.plus(5, ChronoUnit.DAYS), NOW.minus(1, ChronoUnit.DAYS));
        when(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawOld))).thenReturn(Optional.of(stored));

        AuthResponse res = authService.refresh(new RefreshTokenRequest(rawOld));

        assertTrue(stored.isRevoked());
        assertNotEquals(rawOld, res.refreshToken());
        verify(refreshTokenRepository).save(stored);
    }

    @Test
    void refreshRejectsRevokedToken() {
        User user = new User("owner@smartslot.local", "hash", "Shop Owner", null, Role.SHOP_OWNER);
        user.setId(UUID.randomUUID());

        String raw = "revoked-token";
        RefreshToken stored = new RefreshToken(user, TokenHashUtil.sha256Hex(raw), NOW.plus(5, ChronoUnit.DAYS), NOW.minus(1, ChronoUnit.DAYS));
        stored.setRevokedAt(NOW.minus(1, ChronoUnit.HOURS));
        when(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(raw))).thenReturn(Optional.of(stored));

        assertThrows(UnauthorizedException.class, () -> authService.refresh(new RefreshTokenRequest(raw)));
    }

    @Test
    void forgotPasswordDoesNotRevealUnknownEmail() {
        when(userRepository.findByEmail("missing@smartslot.local")).thenReturn(Optional.empty());
        authService.forgotPassword(new ForgotPasswordRequest("missing@smartslot.local"));
        verify(passwordResetTokenRepository, never()).save(any());
        verify(resetEmailService, never()).sendResetLink(any(), any());
    }

    @Test
    void resetPasswordUpdatesHashMarksTokenUsedAndRevokesSessions() {
        User user = new User("cust@smartslot.local", "old-hash", "Customer", null, Role.CUSTOMER);
        user.setId(UUID.randomUUID());
        String raw = "reset-secret-token";
        PasswordResetToken token = new PasswordResetToken(user, TokenHashUtil.sha256Hex(raw), NOW.plus(20, ChronoUnit.MINUTES), NOW);

        when(passwordResetTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(raw))).thenReturn(Optional.of(token));
        when(passwordEncoder.encode("NewStrong@99")).thenReturn("new-bcrypt-hash");

        authService.resetPassword(new ResetPasswordRequest(raw, "NewStrong@99"));

        ArgumentCaptor<User> savedUser = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(savedUser.capture());
        assertEquals("new-bcrypt-hash", savedUser.getValue().getPasswordHash());
        assertTrue(token.isUsed());
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(user.getId()), eq(NOW));
    }
}
