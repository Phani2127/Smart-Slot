package com.smartslot.appointment.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record AppointmentServiceItemDto(
        UUID serviceId,
        String serviceName,
        int durationMinutes,
        BigDecimal price
) {
}
