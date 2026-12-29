package com.smartslot.availability.repository;

import com.smartslot.availability.entity.EmployeeBreak;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeBreakRepository extends JpaRepository<EmployeeBreak, UUID> {

    List<EmployeeBreak> findByEmployeeIdOrderByDayOfWeekAscStartTimeAsc(UUID employeeId);

    List<EmployeeBreak> findByEmployeeIdInAndDayOfWeekOrderByStartTimeAsc(Collection<UUID> employeeIds, short dayOfWeek);

    Optional<EmployeeBreak> findByIdAndEmployeeId(UUID id, UUID employeeId);
}
