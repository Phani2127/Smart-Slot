package com.smartslot.admin.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminAskResponse(
        String answer,
        boolean aiGenerated,
        String model,
        Instant generatedAt,
        String intent,
        String detectedRange,
        String detectedRangeLabel,
        List<MetricPill> metrics,
        ChartSpec chart,
        List<String> followUps
) {
    /** Backwards-compatible constructor for simple text-only callers. */
    public AdminAskResponse(String answer, boolean aiGenerated, String model, Instant generatedAt) {
        this(answer, aiGenerated, model, generatedAt, "OVERVIEW", null, null, List.of(), null, List.of());
    }

    public record MetricPill(
            String label,
            String value,
            String sub,
            String tone
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChartSpec(
            String type,
            String title,
            String subtitle,
            String valuePrefix,
            String valueSuffix,
            List<String> seriesLabels,
            List<ChartPoint> points
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChartPoint(
            String label,
            String sublabel,
            double value,
            Double secondaryValue,
            Double tertiaryValue,
            String delta,
            String linkPath
    ) {
    }
}
