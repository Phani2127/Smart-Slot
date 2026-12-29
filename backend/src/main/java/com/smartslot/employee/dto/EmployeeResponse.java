package com.smartslot.employee.dto;

import java.util.List;
import java.util.UUID;

public record EmployeeResponse(
        UUID id,
        UUID shopId,
        String fullName,
        String title,
        String phone,
        String email,
        String avatarUrl,
        boolean active,
        String portalToken,
        List<AssignedServiceInfo> services
) {
    public record AssignedServiceInfo(UUID serviceId, String serviceName, boolean available) {}
}
