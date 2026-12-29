package com.smartslot.employee.entity;

import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.shop.entity.Shop;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "employee_services")
public class EmployeeServiceMapping {

    @EmbeddedId
    private EmployeeServiceId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("employeeId")
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("serviceId")
    @JoinColumn(name = "service_id", nullable = false)
    private ShopServiceEntity service;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(name = "is_available", nullable = false)
    private boolean available = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EmployeeServiceMapping() {
    }

    public EmployeeServiceMapping(Employee employee, ShopServiceEntity service, Shop shop, boolean available) {
        this.id = new EmployeeServiceId(employee.getId(), service.getId());
        this.employee = employee;
        this.service = service;
        this.shop = shop;
        this.available = available;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public EmployeeServiceId getId() { return id; }
    public Employee getEmployee() { return employee; }
    public ShopServiceEntity getService() { return service; }
    public Shop getShop() { return shop; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
}
