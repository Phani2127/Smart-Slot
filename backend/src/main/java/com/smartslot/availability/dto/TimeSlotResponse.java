package com.smartslot.availability.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TimeSlotResponse(
        Instant startTime,
        Instant endTime,
        String localStartTime,
        String localEndTime,
        int availableEmployeeCount,
        List<UUID> availableEmployeeIds
) {
}
