package com.smartslot.admin.dto;

import java.time.Instant;
import java.util.List;

public record AdminAiBriefResponse(
        String headline,
        int healthScore,
        List<String> highlights,
        List<AiAlert> alerts,
        List<String> recommendations,
        boolean aiGenerated,
        String model,
        Instant generatedAt
) {
    public record AiAlert(
            String severity,
            String title,
            String detail,
            String actionPath,
            String actionLabel
    ) {
    }
}
