package com.smartslot.appointment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record BookAppointmentRequest(
        @NotNull(message = "Shop ID is required")
        UUID shopId,

        UUID serviceId,

        @Size(max = 10, message = "You can book up to 10 services per appointment")
        List<UUID> serviceIds,

        UUID employeeId,

        @NotNull(message = "Start time is required")
        Instant startTime,

        @Size(max = 1000)
        String customerNotes
) {
    /** Backwards-compatible constructor for single-service booking requests. */
    public BookAppointmentRequest(UUID shopId, UUID serviceId, UUID employeeId,
                                  Instant startTime, String customerNotes) {
        this(shopId, serviceId, serviceId != null ? List.of(serviceId) : List.of(),
                employeeId, startTime, customerNotes);
    }

    /** Returns deduplicated service IDs in selection order from either serviceIds or legacy serviceId. */
    public List<UUID> resolvedServiceIds() {
        Set<UUID> unique = new LinkedHashSet<>();
        if (serviceIds != null) {
            for (UUID id : serviceIds) {
                if (id != null) unique.add(id);
            }
        }
        if (unique.isEmpty() && serviceId != null) {
            unique.add(serviceId);
        }
        return new ArrayList<>(unique);
    }
}
