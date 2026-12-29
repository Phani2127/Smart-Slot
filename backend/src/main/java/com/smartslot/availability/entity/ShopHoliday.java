package com.smartslot.availability.entity;

import com.smartslot.shop.entity.Shop;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "shop_holidays")
public class ShopHoliday {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(name = "holiday_date", nullable = false)
    private LocalDate holidayDate;

    @Column(name = "reason", length = 150)
    private String reason;

    @Column(name = "is_recurring_yearly", nullable = false)
    private boolean recurringYearly;

    protected ShopHoliday() {
    }

    public ShopHoliday(Shop shop, LocalDate holidayDate, String reason, boolean recurringYearly) {
        this.shop = shop;
        this.holidayDate = holidayDate;
        this.reason = reason;
        this.recurringYearly = recurringYearly;
    }

    public UUID getId() { return id; }
    public Shop getShop() { return shop; }
    public LocalDate getHolidayDate() { return holidayDate; }
    public void setHolidayDate(LocalDate holidayDate) { this.holidayDate = holidayDate; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public boolean isRecurringYearly() { return recurringYearly; }
    public void setRecurringYearly(boolean recurringYearly) { this.recurringYearly = recurringYearly; }
}
