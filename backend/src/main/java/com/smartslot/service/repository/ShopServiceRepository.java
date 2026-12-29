package com.smartslot.service.repository;

import com.smartslot.service.entity.ShopServiceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopServiceRepository extends JpaRepository<ShopServiceEntity, UUID> {
    List<ShopServiceEntity> findByShopIdOrderByNameAsc(UUID shopId);
    List<ShopServiceEntity> findByShopIdAndActiveTrueOrderByNameAsc(UUID shopId);
    Optional<ShopServiceEntity> findByIdAndShopId(UUID id, UUID shopId);

    @Query("SELECT s.shop.id, MIN(s.price) FROM ShopServiceEntity s WHERE s.shop.id IN :shopIds AND s.active = true GROUP BY s.shop.id")
    List<Object[]> findMinPricesByShopIds(@Param("shopIds") List<UUID> shopIds);
}
