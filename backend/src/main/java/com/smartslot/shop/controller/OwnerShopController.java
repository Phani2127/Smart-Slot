package com.smartslot.shop.controller;

import com.smartslot.common.dto.MessageResponse;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.dto.ShopDetailResponse;
import com.smartslot.shop.dto.ShopImageResponse;
import com.smartslot.shop.dto.ShopRequest;
import com.smartslot.shop.service.ShopService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/owner/shops")
@Tag(name = "Owner Shops", description = "Shop onboarding, updates, and image management for shop owners")
public class OwnerShopController {

    private final ShopService shopService;

    public OwnerShopController(ShopService shopService) {
        this.shopService = shopService;
    }

    @GetMapping
    @Operation(summary = "List shops owned by the current shop owner")
    public List<ShopDetailResponse> listMyShops(@AuthenticationPrincipal UserPrincipal principal) {
        return shopService.listMyShops(principal.getId());
    }

    @GetMapping("/{shopId}")
    @Operation(summary = "Get details of a shop owned by the current shop owner")
    public ShopDetailResponse getShop(@AuthenticationPrincipal UserPrincipal principal,
                                      @PathVariable UUID shopId) {
        return shopService.getOwnerShop(principal, shopId);
    }

    @PostMapping
    @Operation(summary = "Register a new shop (starts in PENDING approval status)")
    public ResponseEntity<ShopDetailResponse> createShop(@AuthenticationPrincipal UserPrincipal principal,
                                                         @Valid @RequestBody ShopRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shopService.createShop(principal, request));
    }

    @PutMapping("/{shopId}")
    @Operation(summary = "Update an existing shop (resubmits REJECTED shops to PENDING)")
    public ShopDetailResponse updateShop(@AuthenticationPrincipal UserPrincipal principal,
                                         @PathVariable UUID shopId,
                                         @Valid @RequestBody ShopRequest request) {
        return shopService.updateShop(principal, shopId, request);
    }

    @PostMapping(value = "/{shopId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload an image for a shop")
    public ResponseEntity<ShopImageResponse> uploadImage(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable UUID shopId,
                                                         @RequestParam("file") MultipartFile file,
                                                         @RequestParam(defaultValue = "false") boolean primary) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shopService.uploadImage(principal, shopId, file, primary));
    }

    @DeleteMapping("/{shopId}/images/{imageId}")
    @Operation(summary = "Delete a shop image")
    public MessageResponse deleteImage(@AuthenticationPrincipal UserPrincipal principal,
                                       @PathVariable UUID shopId,
                                       @PathVariable UUID imageId) {
        shopService.deleteImage(principal, shopId, imageId);
        return new MessageResponse("Shop image deleted");
    }
}
