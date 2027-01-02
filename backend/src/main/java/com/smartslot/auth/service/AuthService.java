package com.smartslot.auth.service;

import com.smartslot.auth.dto.AuthResponse;
import com.smartslot.auth.dto.ForgotPasswordRequest;
import com.smartslot.auth.dto.ForgotPasswordResponse;
import com.smartslot.auth.dto.LoginRequest;
import com.smartslot.auth.dto.LogoutRequest;
import com.smartslot.auth.dto.RefreshTokenRequest;
import com.smartslot.auth.dto.RegisterRequest;
import com.smartslot.auth.dto.ResendVerificationOtpResponse;
import com.smartslot.auth.dto.ResetPasswordRequest;
import com.smartslot.auth.dto.SessionResponse;
import com.smartslot.auth.entity.EmailVerificationOtp;
import com.smartslot.auth.entity.PasswordResetToken;
import com.smartslot.auth.entity.RefreshToken;
import com.smartslot.auth.repository.EmailVerificationOtpRepository;
import com.smartslot.auth.repository.PasswordResetTokenRepository;
import com.smartslot.auth.repository.RefreshTokenRepository;
import com.smartslot.common.util.DevOtpHelper;
import com.smartslot.common.util.TokenHashUtil;
import com.smartslot.config.AppProperties;
import com.smartslot.exception.AppException;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.exception.UnauthorizedException;
import com.smartslot.notification.service.NotificationSseService;
import com.smartslot.security.JwtService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.user.dto.UserResponse;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.mapper.UserMapper;
import com.smartslot.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int OPAQUE_TOKEN_BYTES = 32;
    public static final int EMAIL_OTP_TTL_MINUTES = 10;
    public static final int EMAIL_OTP_RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final String FORGOT_PASSWORD_MESSAGE =
            "If an account matches that email, a password reset code and link have been sent.";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailVerificationOtpRepository emailVerificationOtpRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final PasswordResetEmailService resetEmailService;
    private final NotificationSseService notificationSseService;
    private final AppProperties properties;
    private final DevOtpHelper devOtpHelper;
    private final Clock clock;

    @Autowired
    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       EmailVerificationOtpRepository emailVerificationOtpRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       PasswordResetEmailService resetEmailService,
                       NotificationSseService notificationSseService,
                       AppProperties properties,
                       DevOtpHelper devOtpHelper,
                       Clock clock) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailVerificationOtpRepository = emailVerificationOtpRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.resetEmailService = resetEmailService;
        this.notificationSseService = notificationSseService;
        this.properties = properties;
        this.devOtpHelper = devOtpHelper;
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
        user.setEmailVerified(false);
        user = userRepository.save(user);
        log.info("Registered new {} user {}", user.getRole(), user.getId());

        String rawOtp = createAndSendEmailVerificationOtp(user);
        String devOtp = devOtpHelper.exposeIfAllowed(rawOtp);
        return issueTokenPair(user, userAgent, ipAddress, devOtp);
    }

    @Transactional
    public UserResponse verifyEmail(UUID userId, String rawOtp) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.isEmailVerified()) {
            return UserMapper.toResponse(user);
        }

        String cleanOtp = rawOtp == null ? "" : rawOtp.replaceAll("\\D", "");
        if (cleanOtp.length() != 6) {
            throw new BadRequestException("Enter a valid 6-digit verification code.");
        }

        Instant now = clock.instant();
        EmailVerificationOtp otp = emailVerificationOtpRepository
                .findTopByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(userId)
                .orElseThrow(() -> new BadRequestException("No active verification code found. Please request a new OTP."));

        if (otp.isExpired(now)) {
            otp.setUsedAt(now);
            emailVerificationOtpRepository.save(otp);
            throw new BadRequestException("Verification code has expired. Please request a new OTP.");
        }

        if (otp.getAttempts() >= MAX_OTP_ATTEMPTS) {
            otp.setUsedAt(now);
            emailVerificationOtpRepository.save(otp);
            throw new BadRequestException("Too many incorrect attempts. Please request a new OTP.");
        }

        if (!constantTimeEquals(otp.getCodeHash(), TokenHashUtil.sha256Hex(cleanOtp))) {
            otp.incrementAttempts();
            if (otp.getAttempts() >= MAX_OTP_ATTEMPTS) {
                otp.setUsedAt(now);
            }
            emailVerificationOtpRepository.save(otp);
            int left = Math.max(0, MAX_OTP_ATTEMPTS - otp.getAttempts());
            throw new BadRequestException(left > 0
                    ? "Invalid verification code. " + left + " attempt(s) remaining."
                    : "Too many incorrect attempts. Please request a new OTP.");
        }

        otp.setUsedAt(now);
        emailVerificationOtpRepository.save(otp);
        emailVerificationOtpRepository.invalidateAllActiveByUserId(userId, now);

        user.setEmailVerified(true);
        user = userRepository.save(user);
        log.info("Email verified for user {}", userId);
        return UserMapper.toResponse(user);
    }

    @Transactional
    public ResendVerificationOtpResponse resendVerificationOtp(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        ensureAccountUsable(user);
        if (user.isEmailVerified()) {
            return new ResendVerificationOtpResponse("Your email is already verified.", true, null);
        }

        Instant now = clock.instant();
        emailVerificationOtpRepository.findTopByUserIdOrderByCreatedAtDesc(userId).ifPresent(lastOtp -> {
            long elapsed = Duration.between(lastOtp.getCreatedAt(), now).getSeconds();
            if (elapsed < EMAIL_OTP_RESEND_COOLDOWN_SECONDS) {
                long wait = EMAIL_OTP_RESEND_COOLDOWN_SECONDS - elapsed;
                throw new AppException(HttpStatus.TOO_MANY_REQUESTS,
                        "Please wait " + wait + " seconds before requesting another OTP.");
            }
        });

        String rawOtp = createAndSendEmailVerificationOtp(user);
        return new ResendVerificationOtpResponse(
                "A new 6-digit verification code has been sent to " + user.getEmail() + ".",
                false,
                devOtpHelper.exposeIfAllowed(rawOtp)
        );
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
        return issueTokenPair(user, userAgent, ipAddress, null);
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
        return issueTokenPair(user, effectiveUa, effectiveIp, null);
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
    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        String[] devOtpHolder = new String[1];

        userRepository.findByEmail(normalizedEmail).ifPresent(user -> {
            if (!user.isActive() || user.isBlocked()) {
                return;
            }
            Instant now = clock.instant();
            passwordResetTokenRepository.invalidateAllActiveByUserId(user.getId(), now);

            String rawToken = TokenHashUtil.generateOpaqueToken(OPAQUE_TOKEN_BYTES);
            String tokenHash = TokenHashUtil.sha256Hex(rawToken);
            String rawOtp = generateSixDigitOtp();
            String otpHash = TokenHashUtil.sha256Hex(rawOtp);
            long ttlMinutes = properties.passwordReset() != null ? properties.passwordReset().tokenMinutes() : 30;
            PasswordResetToken resetToken = new PasswordResetToken(
                    user,
                    tokenHash,
                    otpHash,
                    now.plus(ttlMinutes, ChronoUnit.MINUTES),
                    now
            );
            passwordResetTokenRepository.save(resetToken);
            resetEmailService.sendResetLinkAndOtp(user.getEmail(), rawToken, rawOtp);
            devOtpHolder[0] = devOtpHelper.exposeIfAllowed(rawOtp);
        });

        // Always return generic message; devOtp is ONLY set in non-prod profiles for real active accounts
        return new ForgotPasswordResponse(FORGOT_PASSWORD_MESSAGE, devOtpHolder[0]);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        Instant now = clock.instant();
        boolean hasToken = request.token() != null && !request.token().isBlank();
        boolean hasEmailAndOtp = request.email() != null && !request.email().isBlank()
                && request.otp() != null && !request.otp().isBlank();

        if (!hasToken && !hasEmailAndOtp) {
            throw new BadRequestException("Provide either a reset link token or your email and 6-digit OTP.");
        }

        PasswordResetToken resetToken;
        if (hasToken) {
            String tokenHash = TokenHashUtil.sha256Hex(request.token().trim());
            resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                    .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));

            if (resetToken.isUsed() || resetToken.isExpired(now)) {
                throw new BadRequestException("Invalid or expired password reset token");
            }
        } else {
            String normalizedEmail = normalizeEmail(request.email());
            String cleanOtp = request.otp().replaceAll("\\D", "");
            if (cleanOtp.length() != 6) {
                throw new BadRequestException("Enter a valid 6-digit OTP.");
            }
            User targetUser = userRepository.findByEmail(normalizedEmail)
                    .orElseThrow(() -> new BadRequestException("Invalid email or expired reset code"));
            resetToken = passwordResetTokenRepository
                    .findTopByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(targetUser.getId())
                    .orElseThrow(() -> new BadRequestException("Invalid or expired reset code"));

            if (resetToken.isUsed() || resetToken.isExpired(now) || resetToken.getOtpCodeHash() == null) {
                throw new BadRequestException("Invalid or expired reset code");
            }
            if (resetToken.getOtpAttempts() >= MAX_OTP_ATTEMPTS) {
                resetToken.setUsedAt(now);
                passwordResetTokenRepository.save(resetToken);
                throw new BadRequestException("Too many incorrect OTP attempts. Please request a new reset code.");
            }
            if (!constantTimeEquals(resetToken.getOtpCodeHash(), TokenHashUtil.sha256Hex(cleanOtp))) {
                resetToken.incrementOtpAttempts();
                if (resetToken.getOtpAttempts() >= MAX_OTP_ATTEMPTS) {
                    resetToken.setUsedAt(now);
                }
                passwordResetTokenRepository.save(resetToken);
                int left = Math.max(0, MAX_OTP_ATTEMPTS - resetToken.getOtpAttempts());
                throw new BadRequestException(left > 0
                        ? "Invalid reset OTP. " + left + " attempt(s) remaining."
                        : "Too many incorrect OTP attempts. Please request a new reset code.");
            }
        }

        User user = resetToken.getUser();
        ensureAccountUsable(user);

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);
        passwordResetTokenRepository.invalidateAllActiveByUserId(user.getId(), now);

        // Invalidate all existing sessions after a password change
        refreshTokenRepository.revokeAllActiveByUserId(userIdOrThrow(user), now);
        notificationSseService.disconnectUser(user.getId());
        log.info("Password reset completed and active sessions revoked for user {}", user.getId());
    }

    private String createAndSendEmailVerificationOtp(User user) {
        Instant now = clock.instant();
        emailVerificationOtpRepository.invalidateAllActiveByUserId(user.getId(), now);

        String rawOtp = generateSixDigitOtp();
        String codeHash = TokenHashUtil.sha256Hex(rawOtp);
        emailVerificationOtpRepository.save(new EmailVerificationOtp(
                user,
                codeHash,
                now.plus(EMAIL_OTP_TTL_MINUTES, ChronoUnit.MINUTES),
                now
        ));
        resetEmailService.sendVerificationOtp(user.getEmail(), user.getFullName(), rawOtp, EMAIL_OTP_TTL_MINUTES);
        return rawOtp;
    }

    private AuthResponse issueTokenPair(User user, String userAgent, String ipAddress, String devVerificationOtp) {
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
                UserMapper.toResponse(user),
                devVerificationOtp
        );
    }

    private String generateSixDigitOtp() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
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
