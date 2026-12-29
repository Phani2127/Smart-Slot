package com.smartslot.favourite.repository;

import com.smartslot.favourite.entity.FavouriteShop;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FavouriteShopRepository extends JpaRepository<FavouriteShop, UUID> {

    @Query("""
            SELECT f FROM FavouriteShop f
            JOIN FETCH f.shop s
            JOIN FETCH s.category
            WHERE f.customer.id = :customerId
              AND s.approvalStatus = com.smartslot.shop.entity.ApprovalStatus.APPROVED
              AND s.active = true
            ORDER BY f.createdAt DESC
            """)
    List<FavouriteShop> findDiscoverableByCustomerId(@Param("customerId") UUID customerId);

    @Query("""
            SELECT f.shop.id FROM FavouriteShop f
            JOIN f.shop s
            WHERE f.customer.id = :customerId
              AND s.approvalStatus = com.smartslot.shop.entity.ApprovalStatus.APPROVED
              AND s.active = true
            ORDER BY f.createdAt DESC
            """)
    List<UUID> findDiscoverableShopIdsByCustomerId(@Param("customerId") UUID customerId);

    Optional<FavouriteShop> findByCustomerIdAndShopId(UUID customerId, UUID shopId);

    boolean existsByCustomerIdAndShopId(UUID customerId, UUID shopId);

    void deleteByCustomerIdAndShopId(UUID customerId, UUID shopId);
}
