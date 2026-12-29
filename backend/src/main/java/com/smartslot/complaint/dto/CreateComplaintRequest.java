package com.smartslot.complaint.dto;

import com.smartslot.complaint.entity.ComplaintCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateComplaintRequest(
        @NotNull(message = "Shop ID is required")
        UUID shopId,

        UUID appointmentId,

        @NotNull(message = "Complaint category is required")
        ComplaintCategory category,

        @NotBlank(message = "Description is required")
        @Size(max = 2000)
        String description
) {
}
