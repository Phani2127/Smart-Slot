package com.smartslot.admin.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateAdminSettingsRequest(
        @NotNull(message = "aiDashboardEnabled is required")
        Boolean aiDashboardEnabled
) {
}
