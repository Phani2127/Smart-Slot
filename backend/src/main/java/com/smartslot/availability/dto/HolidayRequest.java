package com.smartslot.availability.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record HolidayRequest(
        @NotNull
        LocalDate holidayDate,
        @Size(max = 150)
        String reason,
        Boolean recurringYearly
) {
}
