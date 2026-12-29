package com.smartslot.shop.dto;

import com.smartslot.shop.entity.ApprovalStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ShopImageResponse(
        UUID id,
        String imageUrl,
        boolean primary,
        int sortOrder
) {
}
