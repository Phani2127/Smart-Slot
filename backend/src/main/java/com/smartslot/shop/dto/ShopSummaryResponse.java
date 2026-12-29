package com.smartslot.shop.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ShopSummaryResponse(
        UUID id,
        String name,
        String description,
        UUID categoryId,
        String categoryName,
        String addressLine,
        String area,
        String city,
        String state,
        String postalCode,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal avgRating,
        int reviewCount,
        Integer distanceMeters,
        BigDecimal minPrice,
        String primaryImageUrl
) {
}
