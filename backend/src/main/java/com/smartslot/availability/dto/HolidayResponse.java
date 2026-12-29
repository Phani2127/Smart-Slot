package com.smartslot.availability.dto;

import java.time.LocalDate;
import java.util.UUID;

public record HolidayResponse(
        UUID id,
        UUID ownerId,
        LocalDate holidayDate,
        String reason,
        boolean recurringYearly
) {
}
