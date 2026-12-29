package com.smartslot.service.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ShopServiceResponse(
        UUID id,
        UUID shopId,
        String name,
        String description,
        BigDecimal price,
        int durationMinutes,
        boolean active
) {
}
