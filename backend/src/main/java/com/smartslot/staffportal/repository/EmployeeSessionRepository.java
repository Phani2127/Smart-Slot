package com.smartslot.staffportal.repository;

import com.smartslot.staffportal.entity.EmployeeSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeSessionRepository extends JpaRepository<EmployeeSession, UUID> {

    Optional<EmployeeSession> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE EmployeeSession s SET s.revokedAt = :now WHERE s.employee.id = :employeeId AND s.revokedAt IS NULL")
    int revokeAllActiveByEmployeeId(@Param("employeeId") UUID employeeId, @Param("now") Instant now);
}
