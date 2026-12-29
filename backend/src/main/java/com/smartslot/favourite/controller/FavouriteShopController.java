package com.smartslot.favourite.controller;

import com.smartslot.favourite.dto.FavouriteStatusResponse;
import com.smartslot.favourite.service.FavouriteShopService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.dto.ShopSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/customer/favourites")
@Tag(name = "Customer Favourites", description = "Save and manage favourite salons, spas, and other shops")
public class FavouriteShopController {

    private final FavouriteShopService favouriteShopService;

    public FavouriteShopController(FavouriteShopService favouriteShopService) {
        this.favouriteShopService = favouriteShopService;
    }

    @GetMapping
    @Operation(summary = "List the authenticated customer's saved favourite shops")
    public List<ShopSummaryResponse> list(@AuthenticationPrincipal UserPrincipal principal) {
        return favouriteShopService.listFavourites(principal.getId());
    }

    @GetMapping("/ids")
    @Operation(summary = "List IDs of the authenticated customer's saved favourite shops")
    public List<UUID> listIds(@AuthenticationPrincipal UserPrincipal principal) {
        return favouriteShopService.listFavouriteIds(principal.getId());
    }

    @PostMapping("/{shopId}")
    @Operation(summary = "Save a shop to favourites (idempotent)")
    public FavouriteStatusResponse add(@AuthenticationPrincipal UserPrincipal principal,
                                       @PathVariable UUID shopId) {
        return favouriteShopService.addFavourite(principal.getId(), shopId);
    }

    @DeleteMapping("/{shopId}")
    @Operation(summary = "Remove a shop from favourites (idempotent)")
    public FavouriteStatusResponse remove(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID shopId) {
        return favouriteShopService.removeFavourite(principal.getId(), shopId);
    }
}
