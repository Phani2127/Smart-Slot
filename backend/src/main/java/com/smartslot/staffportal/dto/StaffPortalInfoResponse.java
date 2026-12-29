package com.smartslot.staffportal.dto;

import java.util.UUID;

public record StaffPortalInfoResponse(
        UUID employeeId,
        String employeeName,
        String title,
        String shopName,
        String categoryName,
        String area,
        String city,
        boolean hasEmployeeEmail,
        String maskedEmployeeEmail,
        String maskedOwnerEmail,
        boolean authenticated
) {
}
