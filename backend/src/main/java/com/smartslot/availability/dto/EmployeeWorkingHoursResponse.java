package com.smartslot.availability.dto;

import java.time.LocalTime;
import java.util.UUID;

public record EmployeeWorkingHoursResponse(
        UUID id,
        UUID employeeId,
        int dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        boolean working
) {
}
