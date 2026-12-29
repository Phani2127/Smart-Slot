package com.smartslot.availability.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record WorkingHoursEntryRequest(
        @NotNull @Min(1) @Max(7)
        Integer dayOfWeek,
        LocalTime openTime,
        LocalTime closeTime,
        @NotNull
        Boolean closed
) {
}
