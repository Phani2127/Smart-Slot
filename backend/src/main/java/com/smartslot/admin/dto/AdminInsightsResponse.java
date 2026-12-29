package com.smartslot.admin.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminInsightsResponse(
        String range,
        String rangeLabel,
        LocalDate rangeStart,
        LocalDate rangeEnd,
        AdminDashboardResponse summary,
        long periodUsers,
        long periodShops,
        long periodApprovedShops,
        long periodAppointments,
        long periodConfirmed,
        long periodCompleted,
        long periodCancelled,
        long periodNoShow,
        long periodOpenComplaints,
        long noShowAppointments,
        long newUsersLast7Days,
        long newShopsLast7Days,
        long newBookingsLast7Days,
        double completionRate,
        double cancellationRate,
        int healthScore,
        List<DailyTrendPoint> dailyTrend,
        List<CategoryInsight> topCategories,
        List<TopShopItem> topShops,
        List<PendingShopItem> pendingShopsPreview,
        List<OpenComplaintItem> openComplaintsPreview,
        Instant generatedAt
) {
    public record DailyTrendPoint(
            LocalDate date,
            String label,
            long total,
            long completed,
            long cancelled,
            long confirmed
    ) {
    }

    public record CategoryInsight(
            UUID categoryId,
            String categoryName,
            long approvedShops,
            long totalAppointments
    ) {
    }

    public record TopShopItem(
            UUID shopId,
            String shopName,
            String categoryName,
            BigDecimal avgRating,
            int reviewCount,
            long totalAppointments,
            long openComplaints
    ) {
    }

    public record PendingShopItem(
            UUID shopId,
            String shopName,
            String categoryName,
            String ownerName,
            String location,
            Instant submittedAt
    ) {
    }

    public record OpenComplaintItem(
            UUID complaintId,
            UUID shopId,
            String shopName,
            String category,
            String description,
            Instant createdAt
    ) {
    }
}
