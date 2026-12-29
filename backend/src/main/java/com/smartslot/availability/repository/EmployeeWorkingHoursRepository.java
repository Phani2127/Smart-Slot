package com.smartslot.availability.repository;

import com.smartslot.availability.entity.EmployeeWorkingHours;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeWorkingHoursRepository extends JpaRepository<EmployeeWorkingHours, UUID> {

    List<EmployeeWorkingHours> findByEmployeeIdOrderByDayOfWeekAsc(UUID employeeId);

    Optional<EmployeeWorkingHours> findByEmployeeIdAndDayOfWeek(UUID employeeId, short dayOfWeek);

    List<EmployeeWorkingHours> findByEmployeeIdInAndDayOfWeek(Collection<UUID> employeeIds, short dayOfWeek);
}
