package com.smartslot.review.dto;

import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(
        UUID id,
        UUID appointmentId,
        UUID shopId,
        UUID customerId,
        String customerName,
        int rating,
        String comment,
        String ownerReply,
        Instant ownerRepliedAt,
        Instant createdAt
) {
}
