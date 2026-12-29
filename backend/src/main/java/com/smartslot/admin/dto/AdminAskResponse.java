package com.smartslot.admin.dto;

import java.time.Instant;

public record AdminAskResponse(
        String answer,
        boolean aiGenerated,
        String model,
        Instant generatedAt
) {
}
