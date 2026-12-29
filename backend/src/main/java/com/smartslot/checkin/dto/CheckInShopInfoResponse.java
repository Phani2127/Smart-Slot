package com.smartslot.checkin.dto;

import java.util.UUID;

public record CheckInShopInfoResponse(
        UUID shopId,
        String shopName,
        String categoryName,
        String addressLine,
        String area,
        String city,
        String timezone,
        String primaryImageUrl
) {
}
