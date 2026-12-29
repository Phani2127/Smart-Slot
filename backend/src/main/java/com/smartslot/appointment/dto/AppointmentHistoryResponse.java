package com.smartslot.appointment.dto;

import com.smartslot.appointment.entity.AppointmentStatus;

import java.time.Instant;
import java.util.UUID;

public record AppointmentHistoryResponse(
        UUID id,
        UUID appointmentId,
        AppointmentStatus oldStatus,
        AppointmentStatus newStatus,
        Instant oldStartTime,
        Instant newStartTime,
        UUID changedById,
        String changedByName,
        String note,
        Instant createdAt
) {
}
