package com.smartslot.complaint.dto;

import com.smartslot.complaint.entity.ComplaintStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateComplaintRequest(
        @NotNull(message = "Status is required")
        ComplaintStatus status,

        @Size(max = 2000)
        String adminNotes
) {
}
