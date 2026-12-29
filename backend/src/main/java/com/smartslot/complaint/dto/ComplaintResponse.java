package com.smartslot.complaint.dto;

import com.smartslot.complaint.entity.ComplaintCategory;
import com.smartslot.complaint.entity.ComplaintStatus;

import java.time.Instant;
import java.util.UUID;

public record ComplaintResponse(
        UUID id,
        UUID shopId,
        String shopName,
        UUID reporterId,
        String reporterName,
        UUID appointmentId,
        ComplaintCategory category,
        String description,
        ComplaintStatus status,
        String adminNotes,
        UUID resolvedById,
        Instant resolvedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
