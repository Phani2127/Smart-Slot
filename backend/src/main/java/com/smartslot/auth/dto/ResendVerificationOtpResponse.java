package com.smartslot.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResendVerificationOtpResponse(
        String message,
        boolean emailVerified,
        String devOtp
) {
}
