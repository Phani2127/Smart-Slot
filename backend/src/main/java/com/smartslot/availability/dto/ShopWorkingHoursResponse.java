package com.smartslot.availability.dto;

import java.time.LocalTime;
import java.util.UUID;

public record ShopWorkingHoursResponse(
        UUID id,
        UUID shopId,
        int dayOfWeek,
        LocalTime openTime,
        LocalTime closeTime,
        boolean closed
) {
}
