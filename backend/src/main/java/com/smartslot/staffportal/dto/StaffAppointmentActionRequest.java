package com.smartslot.staffportal.dto;

import jakarta.validation.constraints.Size;

public record StaffAppointmentActionRequest(
        @Size(max = 500, message = "Note must be 500 characters or fewer")
        String note
) {
}
