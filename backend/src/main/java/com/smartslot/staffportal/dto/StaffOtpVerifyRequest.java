package com.smartslot.staffportal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record StaffOtpVerifyRequest(
        @NotBlank(message = "OTP is required")
        @Pattern(regexp = "^\\d{6}$", message = "Enter the 6-digit OTP")
        String otp
) {
}
