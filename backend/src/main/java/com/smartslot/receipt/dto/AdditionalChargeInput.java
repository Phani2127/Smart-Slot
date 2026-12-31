package com.smartslot.receipt.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AdditionalChargeInput(
        @NotBlank(message = "Charge label is required")
        @Size(max = 160, message = "Charge label cannot exceed 160 characters")
        String label,
        @NotNull(message = "Charge amount is required")
        @DecimalMin(value = "0.00", message = "Charge amount cannot be negative")
        BigDecimal amount
) {
}
