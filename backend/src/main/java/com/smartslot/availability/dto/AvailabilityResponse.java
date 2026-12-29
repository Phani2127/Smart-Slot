package com.smartslot.availability.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AvailabilityResponse(
        UUID shopId,
        UUID serviceId,
        UUID employeeId,
        LocalDate date,
        String timezone,
        int durationMinutes,
        int slotIntervalMinutes,
        String message,
        List<TimeSlotResponse> slots
) {
}
