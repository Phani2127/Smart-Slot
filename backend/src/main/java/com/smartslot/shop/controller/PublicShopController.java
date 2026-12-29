package com.smartslot.shop.controller;

import com.smartslot.common.dto.PageResponse;
import com.smartslot.employee.dto.EmployeeResponse;
import com.smartslot.employee.service.EmployeeService;
import com.smartslot.service.dto.ShopServiceResponse;
import com.smartslot.service.service.ShopServiceManager;
import com.smartslot.shop.dto.ShopDetailResponse;
import com.smartslot.shop.dto.ShopSummaryResponse;
import com.smartslot.shop.service.ShopService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/shops")
@Tag(name = "Public Shops", description = "Approved shop discovery, nearby PostGIS search, services, and staff")
public class PublicShopController {

    private final ShopService shopService;
    private final ShopServiceManager shopServiceManager;
    private final EmployeeService employeeService;

    public PublicShopController(ShopService shopService,
                                ShopServiceManager shopServiceManager,
                                EmployeeService employeeService) {
        this.shopService = shopService;
        this.shopServiceManager = shopServiceManager;
        this.employeeService = employeeService;
    }

    @GetMapping
    @Operation(summary = "Search approved shops by area, city, category, service, rating, or max price")
    public PageResponse<ShopSummaryResponse> search(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return shopService.searchShopsFallback(categoryId, minRating, maxPrice, area, q, page, size);
    }

    @GetMapping("/nearby")
    @Operation(summary = "Find approved shops sorted by PostGIS distance (pass anyDistance=true to include shops outside radius)")
    public PageResponse<ShopSummaryResponse> nearby(
            @RequestParam double lat,
            @RequestParam double lng,
            @RequestParam(defaultValue = "1000") Double radiusMeters,
            @RequestParam(defaultValue = "false") boolean anyDistance,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return shopService.findNearbyShops(lat, lng, radiusMeters, anyDistance, categoryId, minRating, maxPrice, q, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get approved shop details")
    public ShopDetailResponse getShop(@PathVariable UUID id) {
        return shopService.getPublicShop(id);
    }

    @GetMapping("/{id}/services")
    @Operation(summary = "List active services offered by an approved shop")
    public List<ShopServiceResponse> listServices(@PathVariable UUID id) {
        return shopServiceManager.listPublicByShop(id);
    }

    @GetMapping("/{id}/employees")
    @Operation(summary = "List active employees of an approved shop")
    public List<EmployeeResponse> listEmployees(@PathVariable UUID id) {
        return employeeService.listPublicByShop(id);
    }
}
