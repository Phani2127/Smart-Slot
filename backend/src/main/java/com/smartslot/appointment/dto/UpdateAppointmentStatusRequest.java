package com.smartslot.appointment.dto;

import com.smartslot.appointment.entity.AppointmentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateAppointmentStatusRequest(
        @NotNull(message = "Status is required")
        AppointmentStatus status,

        @Size(max = 500)
        String note
) {
}
