package com.smartslot.appointment.entity;

import com.smartslot.service.entity.ShopServiceEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(
        name = "appointment_services",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_appointment_service",
                columnNames = {"appointment_id", "service_id"}
        )
)
public class AppointmentServiceItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private ShopServiceEntity service;

    @Column(name = "service_name_snapshot", nullable = false, length = 150)
    private String serviceNameSnapshot;

    @Column(name = "duration_minutes_snapshot", nullable = false)
    private int durationMinutesSnapshot;

    @Column(name = "price_snapshot", nullable = false, precision = 12, scale = 2)
    private BigDecimal priceSnapshot;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    protected AppointmentServiceItem() {
    }

    public AppointmentServiceItem(Appointment appointment,
                                  ShopServiceEntity service,
                                  String serviceNameSnapshot,
                                  int durationMinutesSnapshot,
                                  BigDecimal priceSnapshot,
                                  int sortOrder) {
        this.appointment = appointment;
        this.service = service;
        this.serviceNameSnapshot = serviceNameSnapshot;
        this.durationMinutesSnapshot = durationMinutesSnapshot;
        this.priceSnapshot = priceSnapshot;
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public Appointment getAppointment() { return appointment; }
    public ShopServiceEntity getService() { return service; }
    public String getServiceNameSnapshot() { return serviceNameSnapshot; }
    public int getDurationMinutesSnapshot() { return durationMinutesSnapshot; }
    public BigDecimal getPriceSnapshot() { return priceSnapshot; }
    public int getSortOrder() { return sortOrder; }
}
