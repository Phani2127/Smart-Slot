package com.smartslot.appointment.repository;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID>, JpaSpecificationExecutor<Appointment> {

    @Query("""
            SELECT COUNT(a) > 0 FROM Appointment a
            WHERE a.employee.id = :employeeId
              AND a.status = 'CONFIRMED'
              AND a.startTime < :endTime
              AND a.endTime > :startTime
            """)
    boolean existsConfirmedOverlap(@Param("employeeId") UUID employeeId,
                                   @Param("startTime") Instant startTime,
                                   @Param("endTime") Instant endTime);

    @Query("""
            SELECT COUNT(a) > 0 FROM Appointment a
            WHERE a.employee.id = :employeeId
              AND a.status = 'CONFIRMED'
              AND a.id <> :excludeAppointmentId
              AND a.startTime < :endTime
              AND a.endTime > :startTime
            """)
    boolean existsConfirmedOverlapExcluding(@Param("employeeId") UUID employeeId,
                                            @Param("excludeAppointmentId") UUID excludeAppointmentId,
                                            @Param("startTime") Instant startTime,
                                            @Param("endTime") Instant endTime);

    @Query("""
            SELECT a FROM Appointment a
            WHERE a.employee.id IN :employeeIds
              AND a.status = 'CONFIRMED'
              AND a.startTime < :windowEnd
              AND a.endTime > :windowStart
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findConfirmedOverlappingForEmployees(@Param("employeeIds") Collection<UUID> employeeIds,
                                                           @Param("windowStart") Instant windowStart,
                                                           @Param("windowEnd") Instant windowEnd);

    @Query("""
            SELECT a.employee.id, COUNT(a) FROM Appointment a
            WHERE a.employee.id IN :employeeIds
              AND a.status = 'CONFIRMED'
              AND a.startTime >= :dayStart
              AND a.startTime < :dayEnd
            GROUP BY a.employee.id
            """)
    List<Object[]> countConfirmedByEmployeeInWindow(@Param("employeeIds") Collection<UUID> employeeIds,
                                                    @Param("dayStart") Instant dayStart,
                                                    @Param("dayEnd") Instant dayEnd);

    @Query("""
            SELECT a FROM Appointment a
            JOIN FETCH a.customer
            JOIN FETCH a.shop
            JOIN FETCH a.service
            JOIN FETCH a.employee
            WHERE a.status = 'CONFIRMED'
              AND a.customer IS NOT NULL
              AND a.startTime > :windowStart
              AND a.startTime <= :windowEnd
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findConfirmedCustomerAppointmentsInWindow(@Param("windowStart") Instant windowStart,
                                                                @Param("windowEnd") Instant windowEnd);

    long countByStatus(AppointmentStatus status);

    long countByStartTimeGreaterThanEqualAndStartTimeLessThan(Instant start, Instant end);

    long countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(AppointmentStatus status, Instant start, Instant end);

    long countByCreatedAtGreaterThanEqual(Instant since);

    interface HourlyBookingCountProjection {
        Integer getHourBucket();
        Long getTotalCount();
        Long getCompletedCount();
        Long getCancelledCount();
        Long getConfirmedCount();
    }

    @Query(value = """
            SELECT
                (CAST(EXTRACT(HOUR FROM a.start_time AT TIME ZONE 'UTC') AS INTEGER) / 4) AS hourBucket,
                COUNT(*) AS totalCount,
                COUNT(*) FILTER (WHERE a.status = 'COMPLETED') AS completedCount,
                COUNT(*) FILTER (WHERE a.status = 'CANCELLED') AS cancelledCount,
                COUNT(*) FILTER (WHERE a.status = 'CONFIRMED') AS confirmedCount
            FROM appointments a
            WHERE a.start_time >= :start AND a.start_time < :end
            GROUP BY (CAST(EXTRACT(HOUR FROM a.start_time AT TIME ZONE 'UTC') AS INTEGER) / 4)
            ORDER BY hourBucket ASC
            """, nativeQuery = true)
    List<HourlyBookingCountProjection> findFourHourBookingCounts(@Param("start") Instant start,
                                                                 @Param("end") Instant end);

    interface DailyBookingCountProjection {
        java.time.LocalDate getDay();
        Long getTotalCount();
        Long getCompletedCount();
        Long getCancelledCount();
        Long getConfirmedCount();
    }

    @Query(value = """
            SELECT
                CAST(a.start_time AT TIME ZONE 'UTC' AS DATE) AS day,
                COUNT(*) AS totalCount,
                COUNT(*) FILTER (WHERE a.status = 'COMPLETED') AS completedCount,
                COUNT(*) FILTER (WHERE a.status = 'CANCELLED') AS cancelledCount,
                COUNT(*) FILTER (WHERE a.status = 'CONFIRMED') AS confirmedCount
            FROM appointments a
            WHERE a.start_time >= :start AND a.start_time < :end
            GROUP BY CAST(a.start_time AT TIME ZONE 'UTC' AS DATE)
            ORDER BY day ASC
            """, nativeQuery = true)
    List<DailyBookingCountProjection> findDailyBookingCounts(@Param("start") Instant start,
                                                             @Param("end") Instant end);

    @Query("""
            SELECT a FROM Appointment a
            JOIN FETCH a.service
            JOIN FETCH a.employee
            WHERE a.shop.id = :shopId
              AND a.customer.id = :customerId
              AND a.status = 'CONFIRMED'
              AND a.startTime >= :windowStart
              AND a.startTime <= :windowEnd
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findEligibleForCheckIn(@Param("shopId") UUID shopId,
                                             @Param("customerId") UUID customerId,
                                             @Param("windowStart") Instant windowStart,
                                             @Param("windowEnd") Instant windowEnd);

    @Query("""
            SELECT a FROM Appointment a
            JOIN FETCH a.shop
            JOIN FETCH a.service
            JOIN FETCH a.employee
            LEFT JOIN FETCH a.customer
            WHERE a.employee.id = :employeeId
              AND a.status = 'CONFIRMED'
            ORDER BY CASE WHEN a.checkedInAt IS NOT NULL THEN 0 ELSE 1 END ASC, a.startTime ASC
            """)
    List<Appointment> findUpcomingForEmployee(@Param("employeeId") UUID employeeId);

    @Query("""
            SELECT a FROM Appointment a
            JOIN FETCH a.shop
            JOIN FETCH a.service
            JOIN FETCH a.employee
            LEFT JOIN FETCH a.customer
            WHERE a.employee.id = :employeeId
              AND a.status IN ('COMPLETED', 'CANCELLED', 'NO_SHOW')
            ORDER BY a.startTime DESC
            """)
    List<Appointment> findHistoryForEmployee(@Param("employeeId") UUID employeeId, Pageable pageable);

    boolean existsByBookingReference(String bookingReference);
}
