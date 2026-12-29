package com.smartslot.employee.repository;

import com.smartslot.employee.entity.EmployeeServiceId;
import com.smartslot.employee.entity.EmployeeServiceMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EmployeeServiceMappingRepository extends JpaRepository<EmployeeServiceMapping, EmployeeServiceId> {
    List<EmployeeServiceMapping> findByEmployeeId(UUID employeeId);
    List<EmployeeServiceMapping> findByShopId(UUID shopId);
    boolean existsByEmployeeIdAndServiceIdAndShopIdAndAvailableTrue(UUID employeeId, UUID serviceId, UUID shopId);
    void deleteByEmployeeIdAndServiceId(UUID employeeId, UUID serviceId);
}
