package com.smartslot.shop.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record ShopRequest(
        @NotNull(message = "Category is required")
        UUID categoryId,

        @NotBlank(message = "Shop name is required")
        @Size(max = 150)
        String name,

        @Size(max = 2000)
        String description,

        @Size(max = 20)
        String phone,

        @NotBlank(message = "Address line is required")
        @Size(max = 255)
        String addressLine,

        @NotBlank(message = "Area/locality is required")
        @Size(max = 120)
        String area,

        @NotBlank(message = "City is required")
        @Size(max = 100)
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 100)
        String state,

        @NotBlank(message = "Postal code is required")
        @Size(max = 20)
        String postalCode,

        @Size(max = 80)
        String country,

        @NotNull(message = "Latitude is required")
        @DecimalMin("-90.0") @DecimalMax("90.0")
        BigDecimal latitude,

        @NotNull(message = "Longitude is required")
        @DecimalMin("-180.0") @DecimalMax("180.0")
        BigDecimal longitude,

        @Size(max = 64)
        String timezone,

        @Min(5) @Max(60)
        Integer slotIntervalMinutes,

        @Min(0) @Max(1440)
        Integer minBookingLeadMinutes,

        @Min(1) @Max(365)
        Integer maxAdvanceBookingDays,

        @Min(0) @Max(2880)
        Integer cancellationCutoffMinutes,

        Boolean active
) {
}
