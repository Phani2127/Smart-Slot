package com.smartslot.appointment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record RescheduleRequest(
        @NotNull(message = "New start time is required")
        Instant newStartTime,

        UUID employeeId,

        @Size(max = 500)
        String note
) {
}
