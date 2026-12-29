package com.smartslot.employee.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class EmployeeServiceId implements Serializable {

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    protected EmployeeServiceId() {
    }

    public EmployeeServiceId(UUID employeeId, UUID serviceId) {
        this.employeeId = employeeId;
        this.serviceId = serviceId;
    }

    public UUID getEmployeeId() { return employeeId; }
    public UUID getServiceId() { return serviceId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof EmployeeServiceId that)) return false;
        return Objects.equals(employeeId, that.employeeId) && Objects.equals(serviceId, that.serviceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(employeeId, serviceId);
    }
}
