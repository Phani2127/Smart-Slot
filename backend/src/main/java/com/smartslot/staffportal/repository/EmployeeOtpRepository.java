package com.smartslot.staffportal.repository;

import com.smartslot.staffportal.entity.EmployeeOtp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeOtpRepository extends JpaRepository<EmployeeOtp, UUID> {

    Optional<EmployeeOtp> findTopByEmployeeIdAndUsedAtIsNullOrderByCreatedAtDesc(UUID employeeId);

    Optional<EmployeeOtp> findTopByEmployeeIdOrderByCreatedAtDesc(UUID employeeId);

    @Modifying
    @Query("UPDATE EmployeeOtp o SET o.usedAt = :now WHERE o.employee.id = :employeeId AND o.usedAt IS NULL")
    int invalidateAllActiveByEmployeeId(@Param("employeeId") UUID employeeId, @Param("now") Instant now);
}
