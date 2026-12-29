package com.smartslot.admin.dto;

public record AdminDashboardResponse(
        long totalUsers,
        long totalCustomers,
        long totalShopOwners,
        long totalShops,
        long pendingShops,
        long approvedShops,
        long rejectedShops,
        long totalAppointments,
        long confirmedAppointments,
        long completedAppointments,
        long cancelledAppointments,
        long todayAppointments,
        long openComplaints
) {
}
