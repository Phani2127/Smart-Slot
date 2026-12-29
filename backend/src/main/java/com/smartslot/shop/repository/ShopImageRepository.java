package com.smartslot.shop.repository;

import com.smartslot.shop.entity.ShopImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShopImageRepository extends JpaRepository<ShopImage, UUID> {
    List<ShopImage> findByShopIdOrderByPrimaryDescSortOrderAscCreatedAtAsc(UUID shopId);
    List<ShopImage> findByShopIdInOrderByPrimaryDescSortOrderAscCreatedAtAsc(List<UUID> shopIds);
    List<ShopImage> findByShopIdInAndPrimaryTrue(List<UUID> shopIds);
    long countByShopId(UUID shopId);
}
