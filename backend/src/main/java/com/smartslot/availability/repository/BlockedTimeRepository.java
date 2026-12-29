package com.smartslot.availability.repository;

import com.smartslot.availability.entity.BlockedTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BlockedTimeRepository extends JpaRepository<BlockedTime, UUID> {

    List<BlockedTime> findByShopIdOrderByStartTimeAsc(UUID shopId);

    Optional<BlockedTime> findByIdAndShopId(UUID id, UUID shopId);

    @Query("""
            SELECT b FROM BlockedTime b
            WHERE b.shop.id = :shopId
              AND b.startTime < :windowEnd
              AND b.endTime > :windowStart
              AND (b.employee IS NULL OR b.employee.id IN :employeeIds)
            ORDER BY b.startTime ASC
            """)
    List<BlockedTime> findOverlappingForShopAndEmployees(@Param("shopId") UUID shopId,
                                                         @Param("employeeIds") Collection<UUID> employeeIds,
                                                         @Param("windowStart") Instant windowStart,
                                                         @Param("windowEnd") Instant windowEnd);

    @Query("""
            SELECT COUNT(b) > 0 FROM BlockedTime b
            WHERE b.shop.id = :shopId
              AND b.startTime < :endTime
              AND b.endTime > :startTime
              AND (b.employee IS NULL OR b.employee.id = :employeeId)
            """)
    boolean existsOverlapping(@Param("shopId") UUID shopId,
                              @Param("employeeId") UUID employeeId,
                              @Param("startTime") Instant startTime,
                              @Param("endTime") Instant endTime);
}
