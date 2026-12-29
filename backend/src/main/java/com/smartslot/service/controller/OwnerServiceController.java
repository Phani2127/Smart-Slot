package com.smartslot.service.controller;

import com.smartslot.security.UserPrincipal;
import com.smartslot.service.dto.ShopServiceRequest;
import com.smartslot.service.dto.ShopServiceResponse;
import com.smartslot.service.service.ShopServiceManager;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/owner/shops/{shopId}/services")
@Tag(name = "Owner Services", description = "Manage services offered by a shop")
public class OwnerServiceController {

    private final ShopServiceManager shopServiceManager;

    public OwnerServiceController(ShopServiceManager shopServiceManager) {
        this.shopServiceManager = shopServiceManager;
    }

    @GetMapping
    @Operation(summary = "List all services for an owned shop")
    public List<ShopServiceResponse> list(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID shopId) {
        return shopServiceManager.listOwnerByShop(principal, shopId);
    }

    @PostMapping
    @Operation(summary = "Create a new service in an owned shop")
    public ResponseEntity<ShopServiceResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                      @PathVariable UUID shopId,
                                                      @Valid @RequestBody ShopServiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shopServiceManager.create(principal, shopId, request));
    }

    @PutMapping("/{serviceId}")
    @Operation(summary = "Update a service in an owned shop")
    public ShopServiceResponse update(@AuthenticationPrincipal UserPrincipal principal,
                                      @PathVariable UUID shopId,
                                      @PathVariable UUID serviceId,
                                      @Valid @RequestBody ShopServiceRequest request) {
        return shopServiceManager.update(principal, shopId, serviceId, request);
    }

    @PatchMapping("/{serviceId}/status")
    @Operation(summary = "Activate or deactivate a service in an owned shop")
    public ShopServiceResponse setActive(@AuthenticationPrincipal UserPrincipal principal,
                                         @PathVariable UUID shopId,
                                         @PathVariable UUID serviceId,
                                         @RequestParam boolean active) {
        return shopServiceManager.setActive(principal, shopId, serviceId, active);
    }
}
