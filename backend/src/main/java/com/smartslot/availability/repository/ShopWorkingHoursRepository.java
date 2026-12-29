package com.smartslot.availability.repository;

import com.smartslot.availability.entity.ShopWorkingHours;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopWorkingHoursRepository extends JpaRepository<ShopWorkingHours, UUID> {

    List<ShopWorkingHours> findByShopIdOrderByDayOfWeekAsc(UUID shopId);

    Optional<ShopWorkingHours> findByShopIdAndDayOfWeek(UUID shopId, short dayOfWeek);
}
