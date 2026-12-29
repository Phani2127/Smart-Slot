package com.smartslot.employee.repository;

import com.smartslot.employee.entity.Employee;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

    List<Employee> findByShopIdOrderByFullNameAsc(UUID shopId);

    List<Employee> findByShopIdAndActiveTrueOrderByFullNameAsc(UUID shopId);

    Optional<Employee> findByIdAndShopId(UUID id, UUID shopId);

    Optional<Employee> findByPortalToken(String portalToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.id = :id AND e.shop.id = :shopId")
    Optional<Employee> findByIdAndShopIdForUpdate(@Param("id") UUID id, @Param("shopId") UUID shopId);

    @Query("""
            SELECT e FROM Employee e
            JOIN EmployeeServiceMapping esm ON esm.employee.id = e.id
            WHERE e.shop.id = :shopId
              AND e.active = true
              AND esm.service.id = :serviceId
              AND esm.available = true
            ORDER BY e.id ASC
            """)
    List<Employee> findEligibleForService(@Param("shopId") UUID shopId, @Param("serviceId") UUID serviceId);

    @Query("""
            SELECT e FROM Employee e
            JOIN EmployeeServiceMapping esm ON esm.employee.id = e.id
            WHERE e.shop.id = :shopId
              AND e.active = true
              AND esm.service.id IN :serviceIds
              AND esm.available = true
            GROUP BY e
            HAVING COUNT(DISTINCT esm.service.id) = :serviceCount
            ORDER BY e.id ASC
            """)
    List<Employee> findEligibleForAllServices(@Param("shopId") UUID shopId,
                                              @Param("serviceIds") java.util.Collection<UUID> serviceIds,
                                              @Param("serviceCount") long serviceCount);
}
