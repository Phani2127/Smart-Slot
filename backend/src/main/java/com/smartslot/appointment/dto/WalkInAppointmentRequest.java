package com.smartslot.appointment.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record WalkInAppointmentRequest(
        @NotNull(message = "Shop ID is required")
        UUID shopId,

        @NotNull(message = "Service ID is required")
        UUID serviceId,

        UUID employeeId,

        UUID customerId,

        @Size(max = 120)
        String guestName,

        @Size(max = 20)
        String guestPhone,

        @Email(message = "Invalid guest email format")
        @Size(max = 255)
        String guestEmail,

        @NotNull(message = "Start time is required")
        Instant startTime,

        @Size(max = 1000)
        String customerNotes
) {
}
