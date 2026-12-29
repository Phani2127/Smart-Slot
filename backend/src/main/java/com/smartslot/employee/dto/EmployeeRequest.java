package com.smartslot.employee.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmployeeRequest(
        @NotBlank(message = "Employee name is required")
        @Size(max = 120)
        String fullName,

        @Size(max = 80)
        String title,

        @Size(max = 20)
        String phone,

        @Email(message = "Invalid email format")
        @Size(max = 255)
        String email,

        @Size(max = 512)
        String avatarUrl,

        Boolean active
) {
}
