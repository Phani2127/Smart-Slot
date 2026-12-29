package com.smartslot.availability.repository;

import com.smartslot.availability.entity.ShopHoliday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopHolidayRepository extends JpaRepository<ShopHoliday, UUID> {

    List<ShopHoliday> findByShopIdOrderByHolidayDateAsc(UUID shopId);

    Optional<ShopHoliday> findByShopIdAndHolidayDate(UUID shopId, LocalDate holidayDate);

    Optional<ShopHoliday> findByIdAndShopId(UUID id, UUID shopId);

    @Query("""
            SELECT COUNT(h) > 0 FROM ShopHoliday h
            WHERE h.shop.id = :shopId
              AND (
                    h.holidayDate = :date
                    OR (h.recurringYearly = true
                        AND EXTRACT(MONTH FROM h.holidayDate) = :month
                        AND EXTRACT(DAY FROM h.holidayDate) = :day)
                  )
            """)
    boolean isShopHolidayOnDate(@Param("shopId") UUID shopId,
                                @Param("date") LocalDate date,
                                @Param("month") int month,
                                @Param("day") int day);
}
