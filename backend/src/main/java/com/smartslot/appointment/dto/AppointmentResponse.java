package com.smartslot.appointment.dto;

import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.entity.BookingSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AppointmentResponse(
        UUID id,
        String bookingReference,
        UUID shopId,
        String shopName,
        String shopTimezone,
        UUID serviceId,
        String serviceName,
        List<AppointmentServiceItemDto> services,
        UUID employeeId,
        String employeeName,
        UUID customerId,
        String customerName,
        BookingSource bookingSource,
        String guestName,
        String guestPhone,
        String guestEmail,
        Instant startTime,
        Instant endTime,
        int durationMinutesSnapshot,
        BigDecimal priceSnapshot,
        AppointmentStatus status,
        String customerNotes,
        String cancellationReason,
        int rescheduleCount,
        Instant checkedInAt,
        Instant createdAt,
        Instant updatedAt
) {
}
