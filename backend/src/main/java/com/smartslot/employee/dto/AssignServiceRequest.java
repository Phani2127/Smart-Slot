package com.smartslot.employee.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignServiceRequest(
        @NotNull(message = "Service ID is required")
        UUID serviceId,
        Boolean available
) {
}
