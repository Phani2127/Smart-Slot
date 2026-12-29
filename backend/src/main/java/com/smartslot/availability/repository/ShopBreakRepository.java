package com.smartslot.availability.repository;

import com.smartslot.availability.entity.ShopBreak;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopBreakRepository extends JpaRepository<ShopBreak, UUID> {

    List<ShopBreak> findByShopIdOrderByDayOfWeekAscStartTimeAsc(UUID shopId);

    List<ShopBreak> findByShopIdAndDayOfWeekOrderByStartTimeAsc(UUID shopId, short dayOfWeek);

    Optional<ShopBreak> findByIdAndShopId(UUID id, UUID shopId);
}
