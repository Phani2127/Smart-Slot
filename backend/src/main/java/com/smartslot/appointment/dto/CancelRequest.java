package com.smartslot.appointment.dto;

import jakarta.validation.constraints.Size;

public record CancelRequest(
        @Size(max = 500)
        String reason
) {
}
