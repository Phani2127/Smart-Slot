package com.smartslot.shop.dto;

import com.smartslot.shop.entity.ApprovalStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ShopDetailResponse(
        UUID id,
        UUID ownerId,
        String ownerName,
        UUID categoryId,
        String categoryName,
        String name,
        String description,
        String phone,
        String addressLine,
        String area,
        String city,
        String state,
        String postalCode,
        String country,
        BigDecimal latitude,
        BigDecimal longitude,
        String timezone,
        int slotIntervalMinutes,
        int minBookingLeadMinutes,
        int maxAdvanceBookingDays,
        int cancellationCutoffMinutes,
        ApprovalStatus approvalStatus,
        String rejectionReason,
        boolean active,
        BigDecimal avgRating,
        int reviewCount,
        String checkInToken,
        List<ShopImageResponse> images,
        Instant createdAt
) {
}
