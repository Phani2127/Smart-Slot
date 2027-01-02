package com.smartslot.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.smartslot.user.dto.UserResponse;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresInSeconds,
        UserResponse user,
        String devVerificationOtp
) {
    public static AuthResponse bearer(String accessToken,
                                      String refreshToken,
                                      long expiresInSeconds,
                                      UserResponse user) {
        return new AuthResponse(accessToken, refreshToken, "Bearer", expiresInSeconds, user, null);
    }

    public static AuthResponse bearer(String accessToken,
                                      String refreshToken,
                                      long expiresInSeconds,
                                      UserResponse user,
                                      String devVerificationOtp) {
        return new AuthResponse(accessToken, refreshToken, "Bearer", expiresInSeconds, user, devVerificationOtp);
    }

    /**
     * Cookie-based session response returned to browsers so raw JWT and refresh
     * tokens are transmitted strictly via HttpOnly Set-Cookie headers.
     */
    public static AuthResponse cookieSession(long expiresInSeconds, UserResponse user) {
        return new AuthResponse(null, null, "Cookie", expiresInSeconds, user, null);
    }

    public static AuthResponse cookieSession(long expiresInSeconds,
                                             UserResponse user,
                                             String devVerificationOtp) {
        return new AuthResponse(null, null, "Cookie", expiresInSeconds, user, devVerificationOtp);
    }
}
