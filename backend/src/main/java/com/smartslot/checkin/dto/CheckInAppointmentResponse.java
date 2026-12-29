package com.smartslot.checkin.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CheckInAppointmentResponse(
        UUID appointmentId,
        String bookingReference,
        String serviceName,
        String employeeName,
        Instant startTime,
        Instant endTime,
        int durationMinutes,
        BigDecimal price,
        boolean alreadyCheckedIn,
        Instant checkedInAt
) {
}
