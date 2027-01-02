package com.smartslot.auth.controller;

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
import com.smartslot.auth.dto.VerifyEmailRequest;
import com.smartslot.auth.service.AuthService;
import com.smartslot.auth.service.ClientInfoExtractor;
import com.smartslot.common.dto.MessageResponse;
import com.smartslot.exception.UnauthorizedException;
import com.smartslot.security.AuthCookieService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Registration, HttpOnly cookie JWT login, token rotation, logout, and password reset")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookieService;

    public AuthController(AuthService authService, AuthCookieService authCookieService) {
        this.authService = authService;
        this.authCookieService = authCookieService;
    }

    @PostMapping("/register")
    @Operation(summary = "Register a new CUSTOMER or SHOP_OWNER account and issue HttpOnly auth cookies")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletRequest servletRequest,
                                                 HttpServletResponse response) {
        AuthResponse tokens = authService.register(
                request,
                ClientInfoExtractor.extractUserAgent(servletRequest),
                ClientInfoExtractor.extractClientIp(servletRequest)
        );
        authCookieService.addAuthCookies(response, tokens.accessToken(), tokens.expiresInSeconds(), tokens.refreshToken());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(AuthResponse.cookieSession(tokens.expiresInSeconds(), tokens.user(), tokens.devVerificationOtp()));
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify the authenticated user's email address using a 6-digit OTP")
    public UserResponse verifyEmail(@AuthenticationPrincipal UserPrincipal principal,
                                    @Valid @RequestBody VerifyEmailRequest request) {
        return authService.verifyEmail(principal.getId(), request.otp());
    }

    @PostMapping("/resend-verification-otp")
    @Operation(summary = "Resend a 6-digit email verification OTP to the authenticated user")
    public ResendVerificationOtpResponse resendVerificationOtp(@AuthenticationPrincipal UserPrincipal principal) {
        return authService.resendVerificationOtp(principal.getId());
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password and issue HttpOnly auth cookies")
    public AuthResponse login(@Valid @RequestBody LoginRequest request,
                              HttpServletRequest servletRequest,
                              HttpServletResponse response) {
        AuthResponse tokens = authService.login(
                request,
                ClientInfoExtractor.extractUserAgent(servletRequest),
                ClientInfoExtractor.extractClientIp(servletRequest)
        );
        authCookieService.addAuthCookies(response, tokens.accessToken(), tokens.expiresInSeconds(), tokens.refreshToken());
        return AuthResponse.cookieSession(tokens.expiresInSeconds(), tokens.user());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token (from HttpOnly cookie or optional body) and reissue auth cookies")
    public AuthResponse refresh(@RequestBody(required = false) RefreshTokenRequest body,
                                HttpServletRequest request,
                                HttpServletResponse response) {
        String refreshToken = authCookieService.extractRefreshToken(request)
                .orElseGet(() -> body != null && body.refreshToken() != null && !body.refreshToken().isBlank()
                        ? body.refreshToken().trim()
                        : null);
        if (refreshToken == null) {
            authCookieService.clearAuthCookies(response);
            throw new UnauthorizedException("Refresh token is missing");
        }
        AuthResponse tokens = authService.refresh(
                new RefreshTokenRequest(refreshToken),
                ClientInfoExtractor.extractUserAgent(request),
                ClientInfoExtractor.extractClientIp(request)
        );
        authCookieService.addAuthCookies(response, tokens.accessToken(), tokens.expiresInSeconds(), tokens.refreshToken());
        return AuthResponse.cookieSession(tokens.expiresInSeconds(), tokens.user());
    }

    @GetMapping("/sessions")
    @Operation(summary = "List active logged-in devices/sessions for the authenticated user")
    public List<SessionResponse> listSessions(@AuthenticationPrincipal UserPrincipal principal,
                                              HttpServletRequest request) {
        String currentRefresh = authCookieService.extractRefreshToken(request).orElse(null);
        return authService.listActiveSessions(principal.getId(), currentRefresh);
    }

    @DeleteMapping("/sessions/{id}")
    @Operation(summary = "Revoke a specific logged-in session by ID")
    public MessageResponse revokeSession(@AuthenticationPrincipal UserPrincipal principal,
                                         @PathVariable UUID id,
                                         HttpServletRequest request,
                                         HttpServletResponse response) {
        String currentRefresh = authCookieService.extractRefreshToken(request).orElse(null);
        boolean revokedCurrent = authService.revokeSession(principal.getId(), id, currentRefresh);
        if (revokedCurrent) {
            authCookieService.clearAuthCookies(response);
        }
        return new MessageResponse("Session revoked successfully");
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke refresh token (from HttpOnly cookie or optional body) and clear auth cookies")
    public MessageResponse logout(@RequestBody(required = false) LogoutRequest body,
                                  HttpServletRequest request,
                                  HttpServletResponse response) {
        String refreshToken = authCookieService.extractRefreshToken(request)
                .orElseGet(() -> body != null && body.refreshToken() != null && !body.refreshToken().isBlank()
                        ? body.refreshToken().trim()
                        : null);
        if (refreshToken != null) {
            authService.logout(new LogoutRequest(refreshToken));
        }
        authCookieService.clearAuthCookies(response);
        return new MessageResponse("Logged out successfully");
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Revoke all active refresh tokens for the authenticated user and clear auth cookies")
    public MessageResponse logoutAll(@AuthenticationPrincipal UserPrincipal principal,
                                     HttpServletResponse response) {
        authService.logoutAll(principal.getId());
        authCookieService.clearAuthCookies(response);
        return new MessageResponse("All active sessions have been revoked");
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password reset OTP and link (always returns 200 to prevent enumeration)")
    public ForgotPasswordResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return authService.forgotPassword(request);
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password using a single-use reset token and revoke all active sessions")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request,
                                         HttpServletResponse response) {
        authService.resetPassword(request);
        authCookieService.clearAuthCookies(response);
        return new MessageResponse("Password has been reset successfully");
    }
}
