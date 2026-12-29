package com.smartslot.checkin.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ConfirmCheckInRequest(
        @NotNull(message = "appointmentId is required")
        UUID appointmentId
) {
}
