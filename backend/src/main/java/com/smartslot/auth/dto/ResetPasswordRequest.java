package com.smartslot.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Supports resetting password either via the opaque link {@code token}
 * OR via {@code email} + 6-digit {@code otp}.
 */
public record ResetPasswordRequest(
        String token,

        @Email(message = "Enter a valid email address")
        String email,

        String otp,

        @NotBlank(message = "New password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String newPassword
) {
    /** Backwards-compatible constructor for link-token resets and unit tests. */
    public ResetPasswordRequest(String token, String newPassword) {
        this(token, null, null, newPassword);
    }
}
