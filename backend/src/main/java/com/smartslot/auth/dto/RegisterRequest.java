package com.smartslot.auth.dto;

import com.smartslot.user.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must not exceed 120 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email format is invalid")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password,

        @Size(max = 20, message = "Phone number must not exceed 20 characters")
        @Pattern(regexp = "^$|^[+0-9()\\-\\s]{7,20}$", message = "Phone number format is invalid")
        String phone,

        @NotNull(message = "Role is required (CUSTOMER or SHOP_OWNER)")
        Role role
) {
}
