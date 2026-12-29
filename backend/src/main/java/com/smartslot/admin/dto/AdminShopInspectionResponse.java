package com.smartslot.admin.dto;

import com.smartslot.availability.dto.BreakResponse;
import com.smartslot.availability.dto.ShopWorkingHoursResponse;
import com.smartslot.employee.dto.EmployeeResponse;
import com.smartslot.service.dto.ShopServiceResponse;
import com.smartslot.shop.dto.ShopDetailResponse;
import com.smartslot.user.dto.UserResponse;

import java.util.List;

/**
 * Aggregated shop verification payload returned to admins so they can inspect
 * every business detail before approving or rejecting a shop.
 */
public record AdminShopInspectionResponse(
        ShopDetailResponse shop,
        UserResponse owner,
        List<ShopServiceResponse> services,
        List<EmployeeResponse> employees,
        List<ShopWorkingHoursResponse> workingHours,
        List<BreakResponse> breaks
) {
}
