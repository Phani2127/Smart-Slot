package com.smartslot.availability.dto;

import java.time.LocalTime;
import java.util.UUID;

public record BreakResponse(
        UUID id,
        UUID ownerId,
        int dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        String label
) {
}
