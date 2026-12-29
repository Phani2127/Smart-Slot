package com.smartslot.favourite.service;

import com.smartslot.favourite.dto.FavouriteStatusResponse;
import com.smartslot.favourite.entity.FavouriteShop;
import com.smartslot.favourite.repository.FavouriteShopRepository;
import com.smartslot.shop.dto.ShopSummaryResponse;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class FavouriteShopService {

    private final FavouriteShopRepository favouriteRepository;
    private final ShopService shopService;
    private final UserService userService;

    public FavouriteShopService(FavouriteShopRepository favouriteRepository,
                                ShopService shopService,
                                UserService userService) {
        this.favouriteRepository = favouriteRepository;
        this.shopService = shopService;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public List<ShopSummaryResponse> listFavourites(UUID customerId) {
        List<Shop> shops = favouriteRepository.findDiscoverableByCustomerId(customerId)
                .stream()
                .map(FavouriteShop::getShop)
                .toList();
        return shopService.toSummaryList(shops);
    }

    @Transactional(readOnly = true)
    public List<UUID> listFavouriteIds(UUID customerId) {
        return favouriteRepository.findDiscoverableShopIdsByCustomerId(customerId);
    }

    @Transactional
    public FavouriteStatusResponse addFavourite(UUID customerId, UUID shopId) {
        Shop shop = shopService.requirePublicShop(shopId);
        if (!favouriteRepository.existsByCustomerIdAndShopId(customerId, shopId)) {
            User customer = userService.findByIdOrThrow(customerId);
            favouriteRepository.save(new FavouriteShop(customer, shop));
        }
        return new FavouriteStatusResponse(shopId, true);
    }

    @Transactional
    public FavouriteStatusResponse removeFavourite(UUID customerId, UUID shopId) {
        favouriteRepository.deleteByCustomerIdAndShopId(customerId, shopId);
        return new FavouriteStatusResponse(shopId, false);
    }
}
