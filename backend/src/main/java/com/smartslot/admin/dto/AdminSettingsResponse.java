package com.smartslot.admin.dto;

import java.time.Instant;

public record AdminSettingsResponse(
        boolean aiDashboardEnabled,
        Instant updatedAt
) {
}
