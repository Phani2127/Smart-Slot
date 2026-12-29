package com.smartslot.availability.dto;

import java.time.Instant;
import java.util.UUID;

public record BlockedTimeResponse(
        UUID id,
        UUID shopId,
        UUID employeeId,
        String employeeName,
        Instant startTime,
        Instant endTime,
        String reason,
        Instant createdAt
) {
}
