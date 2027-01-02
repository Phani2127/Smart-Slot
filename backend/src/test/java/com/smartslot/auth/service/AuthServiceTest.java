package com.smartslot.auth.service;

import com.smartslot.auth.dto.AuthResponse;
import com.smartslot.auth.dto.ForgotPasswordRequest;
import com.smartslot.auth.dto.ForgotPasswordResponse;
import com.smartslot.auth.dto.LoginRequest;
import com.smartslot.auth.dto.RefreshTokenRequest;
import com.smartslot.auth.dto.RegisterRequest;
import com.smartslot.auth.dto.ResetPasswordRequest;
import com.smartslot.auth.entity.EmailVerificationOtp;
import com.smartslot.auth.entity.PasswordResetToken;
import com.smartslot.auth.entity.RefreshToken;
import com.smartslot.auth.repository.EmailVerificationOtpRepository;
import com.smartslot.auth.repository.PasswordResetTokenRepository;
import com.smartslot.auth.repository.RefreshTokenRepository;
import com.smartslot.common.util.DevOtpHelper;
import com.smartslot.common.util.TokenHashUtil;
import com.smartslot.config.AppProperties;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.UnauthorizedException;
import com.smartslot.notification.service.NotificationSseService;
import com.smartslot.security.JwtService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.user.dto.UserResponse;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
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
    private EmailVerificationOtpRepository emailVerificationOtpRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private PasswordResetEmailService resetEmailService;
    @Mock
    private NotificationSseService notificationSseService;

    private Clock clock;
    private AppProperties props;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        props = new AppProperties(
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
        jwtService = new JwtService(props, clock);
        authService = buildAuthService(DevOtpHelper.fixed(true));
        lenient().when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(emailVerificationOtpRepository.save(any(EmailVerificationOtp.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(passwordResetTokenRepository.save(any(PasswordResetToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private AuthService buildAuthService(DevOtpHelper helper) {
        return new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                emailVerificationOtpRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                resetEmailService,
                notificationSseService,
                props,
                helper,
                clock
        );
    }

    @Test
    void registerCustomerCreatesUserAndIssuesTokensAndDevVerificationOtp() {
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
        assertFalse(res.user().emailVerified());
        assertNotNull(res.devVerificationOtp());
        assertEquals(6, res.devVerificationOtp().length());
        verify(refreshTokenRepository).save(any(RefreshToken.class));
        verify(emailVerificationOtpRepository).save(any(EmailVerificationOtp.class));
        verify(resetEmailService).sendVerificationOtp(eq("ananya@smartslot.local"), eq("Ananya Rao"), eq(res.devVerificationOtp()), anyInt());
    }

    @Test
    void registerAndForgotPasswordHideDevOtpInProduction() {
        AuthService prodService = buildAuthService(DevOtpHelper.fixed(false));
        RegisterRequest req = new RegisterRequest("Prod User", "prod@smartslot.local", "Pass@1234", null, Role.CUSTOMER);
        when(userRepository.existsByEmail("prod@smartslot.local")).thenReturn(false);
        when(passwordEncoder.encode("Pass@1234")).thenReturn("bcrypt-hash");
        User saved = new User("prod@smartslot.local", "bcrypt-hash", "Prod User", null, Role.CUSTOMER);
        saved.setId(UUID.randomUUID());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(saved.getId());
            return u;
        });
        when(userRepository.findByEmail("prod@smartslot.local")).thenReturn(Optional.of(saved));

        AuthResponse regRes = prodService.register(req);
        assertNull(regRes.devVerificationOtp());

        ForgotPasswordResponse fpRes = prodService.forgotPassword(new ForgotPasswordRequest("prod@smartslot.local"));
        assertNull(fpRes.devOtp());
        assertNotNull(fpRes.message());
    }

    @Test
    void devOtpHelperStrictlyBlocksProductionProfiles() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");
        assertTrue(new DevOtpHelper(devEnv, true).isVisible());
        assertFalse(new DevOtpHelper(devEnv, false).isVisible());

        MockEnvironment testEnv = new MockEnvironment();
        testEnv.setActiveProfiles("test");
        assertTrue(new DevOtpHelper(testEnv, true).isVisible());

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        assertFalse(new DevOtpHelper(prodEnv, true).isVisible());

        MockEnvironment mixedEnv = new MockEnvironment();
        mixedEnv.setActiveProfiles("dev", "prod");
        assertFalse(new DevOtpHelper(mixedEnv, true).isVisible());

        MockEnvironment emptyEnv = new MockEnvironment();
        assertFalse(new DevOtpHelper(emptyEnv, true).isVisible());
    }

    @Test
    void verifyEmailAcceptsValidOtpAndMarksUserVerified() {
        User user = new User("new@smartslot.local", "hash", "New User", null, Role.CUSTOMER);
        user.setId(UUID.randomUUID());
        user.setEmailVerified(false);
        EmailVerificationOtp otp = new EmailVerificationOtp(user, TokenHashUtil.sha256Hex("482910"), NOW.plus(10, ChronoUnit.MINUTES), NOW);

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(emailVerificationOtpRepository.findTopByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(user.getId()))
                .thenReturn(Optional.of(otp));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse res = authService.verifyEmail(user.getId(), "482910");

        assertTrue(res.emailVerified());
        assertTrue(otp.isUsed());
    }

    @Test
    void verifyEmailRejectsWrongOtpAndTracksAttempts() {
        User user = new User("new@smartslot.local", "hash", "New User", null, Role.CUSTOMER);
        user.setId(UUID.randomUUID());
        user.setEmailVerified(false);
        EmailVerificationOtp otp = new EmailVerificationOtp(user, TokenHashUtil.sha256Hex("482910"), NOW.plus(10, ChronoUnit.MINUTES), NOW);

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(emailVerificationOtpRepository.findTopByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(user.getId()))
                .thenReturn(Optional.of(otp));

        assertThrows(BadRequestException.class, () -> authService.verifyEmail(user.getId(), "111111"));
        assertEquals(1, otp.getAttempts());
        assertFalse(user.isEmailVerified());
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
        ForgotPasswordResponse res = authService.forgotPassword(new ForgotPasswordRequest("missing@smartslot.local"));
        assertNull(res.devOtp());
        verify(passwordResetTokenRepository, never()).save(any());
        verify(resetEmailService, never()).sendResetLinkAndOtp(any(), any(), any());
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

    @Test
    void resetPasswordViaOtpUpdatesHashAndRevokesSessions() {
        User user = new User("cust@smartslot.local", "old-hash", "Customer", null, Role.CUSTOMER);
        user.setId(UUID.randomUUID());
        PasswordResetToken token = new PasswordResetToken(
                user,
                TokenHashUtil.sha256Hex("opaque-link-token"),
                TokenHashUtil.sha256Hex("654321"),
                NOW.plus(20, ChronoUnit.MINUTES),
                NOW
        );

        when(userRepository.findByEmail("cust@smartslot.local")).thenReturn(Optional.of(user));
        when(passwordResetTokenRepository.findTopByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(user.getId()))
                .thenReturn(Optional.of(token));
        when(passwordEncoder.encode("NewStrong@99")).thenReturn("new-bcrypt-hash");

        authService.resetPassword(new ResetPasswordRequest(null, "cust@smartslot.local", "654321", "NewStrong@99"));

        assertEquals("new-bcrypt-hash", user.getPasswordHash());
        assertTrue(token.isUsed());
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(user.getId()), eq(NOW));
    }
}
