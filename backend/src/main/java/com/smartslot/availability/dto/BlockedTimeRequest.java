package com.smartslot.availability.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record BlockedTimeRequest(
        UUID employeeId,
        @NotNull
        Instant startTime,
        @NotNull
        Instant endTime,
        @Size(max = 200)
        String reason
) {
}
