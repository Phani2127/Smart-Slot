package com.smartslot.auth.service;

import com.smartslot.auth.dto.AuthResponse;
import com.smartslot.auth.dto.ForgotPasswordRequest;
import com.smartslot.auth.dto.LoginRequest;
import com.smartslot.auth.dto.LogoutRequest;
import com.smartslot.auth.dto.RefreshTokenRequest;
import com.smartslot.auth.dto.RegisterRequest;
import com.smartslot.auth.dto.ResetPasswordRequest;
import com.smartslot.auth.dto.SessionResponse;
import com.smartslot.auth.entity.PasswordResetToken;
import com.smartslot.auth.entity.RefreshToken;
import com.smartslot.auth.repository.PasswordResetTokenRepository;
import com.smartslot.auth.repository.RefreshTokenRepository;
import com.smartslot.common.util.TokenHashUtil;
import com.smartslot.config.AppProperties;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.exception.UnauthorizedException;
import com.smartslot.notification.service.NotificationSseService;
import com.smartslot.security.JwtService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.mapper.UserMapper;
import com.smartslot.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int OPAQUE_TOKEN_BYTES = 32;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final PasswordResetEmailService resetEmailService;
    private final NotificationSseService notificationSseService;
    private final AppProperties properties;
    private final Clock clock;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       PasswordResetEmailService resetEmailService,
                       NotificationSseService notificationSseService,
                       AppProperties properties,
                       Clock clock) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.resetEmailService = resetEmailService;
        this.notificationSseService = notificationSseService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        return register(request, null, null);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request, String userAgent, String ipAddress) {
        if (request.role() == Role.ADMIN) {
            throw new BadRequestException("Self-registration as ADMIN is not permitted");
        }

        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        String cleanPhone = (request.phone() == null || request.phone().isBlank()) ? null : request.phone().trim();
        User user = new User(
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                cleanPhone,
                request.role()
        );
        user = userRepository.save(user);
        log.info("Registered new {} user {}", user.getRole(), user.getId());
        return issueTokenPair(user, userAgent, ipAddress);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        return login(request, null, null);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String userAgent, String ipAddress) {
        String normalizedEmail = normalizeEmail(request.email());
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        ensureAccountUsable(user);
        return issueTokenPair(user, userAgent, ipAddress);
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        return refresh(request, null, null);
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request, String userAgent, String ipAddress) {
        Instant now = clock.instant();
        String tokenHash = TokenHashUtil.sha256Hex(request.refreshToken().trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (existing.isRevoked() || existing.isExpired(now)) {
            throw new UnauthorizedException("Refresh token is expired or revoked");
        }

        User user = existing.getUser();
        ensureAccountUsable(user);

        // Rotate refresh token: revoke the old token before issuing a replacement
        existing.setRevokedAt(now);
        refreshTokenRepository.save(existing);

        String effectiveUa = (userAgent != null && !userAgent.isBlank()) ? userAgent : existing.getUserAgent();
        String effectiveIp = (ipAddress != null && !ipAddress.isBlank()) ? ipAddress : existing.getIpAddress();
        return issueTokenPair(user, effectiveUa, effectiveIp);
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listActiveSessions(UUID userId, String currentRefreshToken) {
        Instant now = clock.instant();
        String currentHash = (currentRefreshToken != null && !currentRefreshToken.isBlank())
                ? TokenHashUtil.sha256Hex(currentRefreshToken.trim())
                : null;

        return refreshTokenRepository
                .findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastUsedAtDesc(userId, now)
                .stream()
                .map(rt -> new SessionResponse(
                        rt.getId(),
                        rt.getDeviceLabel() != null && !rt.getDeviceLabel().isBlank()
                                ? rt.getDeviceLabel()
                                : ClientInfoExtractor.describeDevice(rt.getUserAgent()),
                        rt.getUserAgent(),
                        rt.getIpAddress(),
                        rt.getCreatedAt(),
                        rt.getLastUsedAt(),
                        rt.getExpiresAt(),
                        currentHash != null && currentHash.equals(rt.getTokenHash())
                ))
                .toList();
    }

    /**
     * Revokes a single active session owned by the user.
     * Returns true if the revoked session matches the caller's current refresh token.
     */
    @Transactional
    public boolean revokeSession(UUID userId, UUID sessionId, String currentRefreshToken) {
        RefreshToken token = refreshTokenRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        if (!token.isRevoked()) {
            token.setRevokedAt(clock.instant());
            refreshTokenRepository.save(token);
        }
        String currentHash = (currentRefreshToken != null && !currentRefreshToken.isBlank())
                ? TokenHashUtil.sha256Hex(currentRefreshToken.trim())
                : null;
        return currentHash != null && currentHash.equals(token.getTokenHash());
    }

    @Transactional
    public void logout(LogoutRequest request) {
        Instant now = clock.instant();
        String tokenHash = TokenHashUtil.sha256Hex(request.refreshToken().trim());
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevokedAt(now);
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional
    public void logoutAll(UUID userId) {
        refreshTokenRepository.revokeAllActiveByUserId(userId, clock.instant());
        notificationSseService.disconnectUser(userId);
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        userRepository.findByEmail(normalizedEmail).ifPresent(user -> {
            if (!user.isActive() || user.isBlocked()) {
                return;
            }
            Instant now = clock.instant();
            passwordResetTokenRepository.invalidateAllActiveByUserId(user.getId(), now);

            String rawToken = TokenHashUtil.generateOpaqueToken(OPAQUE_TOKEN_BYTES);
            String tokenHash = TokenHashUtil.sha256Hex(rawToken);
            long ttlMinutes = properties.passwordReset() != null ? properties.passwordReset().tokenMinutes() : 30;
            PasswordResetToken resetToken = new PasswordResetToken(
                    user,
                    tokenHash,
                    now.plus(ttlMinutes, ChronoUnit.MINUTES),
                    now
            );
            passwordResetTokenRepository.save(resetToken);
            resetEmailService.sendResetLink(user.getEmail(), rawToken);
        });
        // Always return silently to prevent email enumeration
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        Instant now = clock.instant();
        String tokenHash = TokenHashUtil.sha256Hex(request.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));

        if (resetToken.isUsed() || resetToken.isExpired(now)) {
            throw new BadRequestException("Invalid or expired password reset token");
        }

        User user = resetToken.getUser();
        ensureAccountUsable(user);

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);

        // Invalidate all existing sessions after a password change
        refreshTokenRepository.revokeAllActiveByUserId(userIdOrThrow(user), now);
        notificationSseService.disconnectUser(user.getId());
        log.info("Password reset completed and active sessions revoked for user {}", user.getId());
    }

    private AuthResponse issueTokenPair(User user, String userAgent, String ipAddress) {
        Instant now = clock.instant();

        String rawRefreshToken = TokenHashUtil.generateOpaqueToken(OPAQUE_TOKEN_BYTES);
        String refreshHash = TokenHashUtil.sha256Hex(rawRefreshToken);
        long refreshDays = properties.jwt() != null && properties.jwt().refreshTokenDays() > 0
                ? properties.jwt().refreshTokenDays()
                : 7;
        String deviceLabel = ClientInfoExtractor.describeDevice(userAgent);
        RefreshToken refreshEntity = new RefreshToken(
                user,
                refreshHash,
                now.plus(refreshDays, ChronoUnit.DAYS),
                now,
                deviceLabel,
                userAgent,
                ipAddress
        );
        refreshEntity = refreshTokenRepository.save(refreshEntity);

        // Embed the refresh token ID ("sid") in the access JWT so revoking the session
        // immediately invalidates the access token too (zero 15-minute delay).
        String accessToken = jwtService.generateAccessToken(
                user.getId(), user.getEmail(), user.getRole(), refreshEntity.getId());

        return AuthResponse.bearer(
                accessToken,
                rawRefreshToken,
                jwtService.getAccessTokenExpirySeconds(),
                UserMapper.toResponse(user)
        );
    }

    private UUID userIdOrThrow(User user) {
        return user.getId();
    }

    private void ensureAccountUsable(User user) {
        if (user.isBlocked()) {
            throw new ForbiddenException("Your account has been blocked. Contact support.");
        }
        if (!user.isActive()) {
            throw new ForbiddenException("Your account is inactive.");
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
