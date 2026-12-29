package com.smartslot.availability.repository;

import com.smartslot.availability.entity.EmployeeHoliday;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeHolidayRepository extends JpaRepository<EmployeeHoliday, UUID> {

    List<EmployeeHoliday> findByEmployeeIdOrderByHolidayDateAsc(UUID employeeId);

    Optional<EmployeeHoliday> findByEmployeeIdAndHolidayDate(UUID employeeId, LocalDate holidayDate);

    Optional<EmployeeHoliday> findByIdAndEmployeeId(UUID id, UUID employeeId);

    List<EmployeeHoliday> findByEmployeeIdInAndHolidayDate(Collection<UUID> employeeIds, LocalDate holidayDate);

    boolean existsByEmployeeIdAndHolidayDate(UUID employeeId, LocalDate holidayDate);
}
