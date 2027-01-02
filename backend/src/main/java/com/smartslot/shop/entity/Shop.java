package com.smartslot.shop.entity;

import com.smartslot.category.entity.Category;
import com.smartslot.common.entity.BaseEntity;
import com.smartslot.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Maps to PostgreSQL table {@code shops}.
 * The PostGIS {@code location GEOGRAPHY(POINT, 4326)} column is maintained automatically
 * by database trigger {@code trg_shops_sync_location} whenever latitude/longitude change,
 * and queried directly via native ST_DWithin / ST_Distance SQL in {@code ShopRepository}.
 */
@Entity
@Table(name = "shops")
public class Shop extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "address_line", nullable = false, length = 255)
    private String addressLine;

    @Column(name = "area", nullable = false, length = 120)
    private String area;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "state", nullable = false, length = 100)
    private String state;

    @Column(name = "postal_code", nullable = false, length = 20)
    private String postalCode;

    @Column(name = "country", nullable = false, length = 80)
    private String country = "India";

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone = "Asia/Kolkata";

    @Column(name = "slot_interval_minutes", nullable = false)
    private int slotIntervalMinutes = 15;

    @Column(name = "min_booking_lead_minutes", nullable = false)
    private int minBookingLeadMinutes = 15;

    @Column(name = "max_advance_booking_days", nullable = false)
    private int maxAdvanceBookingDays = 30;

    @Column(name = "cancellation_cutoff_minutes", nullable = false)
    private int cancellationCutoffMinutes = 120;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 20)
    private ApprovalStatus approvalStatus = ApprovalStatus.PENDING;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "avg_rating", nullable = false, precision = 3, scale = 2)
    private BigDecimal avgRating = new BigDecimal("0.00");

    @Column(name = "review_count", nullable = false)
    private int reviewCount = 0;

    @Column(name = "check_in_token", nullable = false, unique = true, updatable = false, length = 64)
    private String checkInToken;

    protected Shop() {
    }

    public Shop(User owner, Category category, String name, String addressLine, String area,
                String city, String state, String postalCode, BigDecimal latitude, BigDecimal longitude) {
        this.owner = owner;
        this.category = category;
        this.name = name;
        this.addressLine = addressLine;
        this.area = area;
        this.city = city;
        this.state = state;
        this.postalCode = postalCode;
        this.latitude = latitude;
        this.longitude = longitude;
        this.checkInToken = generateCheckInToken();
    }

    @jakarta.persistence.PrePersist
    protected void ensureCheckInToken() {
        if (this.checkInToken == null || this.checkInToken.isBlank()) {
            this.checkInToken = generateCheckInToken();
        }
    }

    public static String generateCheckInToken() {
        return com.smartslot.common.util.TokenHashUtil.generateOpaqueToken(24);
    }

    public boolean isPubliclyDiscoverable() {
        return approvalStatus == ApprovalStatus.APPROVED && active;
    }

    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddressLine() { return addressLine; }
    public void setAddressLine(String addressLine) { this.addressLine = addressLine; }
    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public int getSlotIntervalMinutes() { return slotIntervalMinutes; }
    public void setSlotIntervalMinutes(int slotIntervalMinutes) { this.slotIntervalMinutes = slotIntervalMinutes; }
    public int getMinBookingLeadMinutes() { return minBookingLeadMinutes; }
    public void setMinBookingLeadMinutes(int minBookingLeadMinutes) { this.minBookingLeadMinutes = minBookingLeadMinutes; }
    public int getMaxAdvanceBookingDays() { return maxAdvanceBookingDays; }
    public void setMaxAdvanceBookingDays(int maxAdvanceBookingDays) { this.maxAdvanceBookingDays = maxAdvanceBookingDays; }
    public int getCancellationCutoffMinutes() { return cancellationCutoffMinutes; }
    public void setCancellationCutoffMinutes(int cancellationCutoffMinutes) { this.cancellationCutoffMinutes = cancellationCutoffMinutes; }
    public ApprovalStatus getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(ApprovalStatus approvalStatus) { this.approvalStatus = approvalStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public User getApprovedBy() { return approvedBy; }
    public void setApprovedBy(User approvedBy) { this.approvedBy = approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public BigDecimal getAvgRating() { return avgRating; }
    public void setAvgRating(BigDecimal avgRating) { this.avgRating = avgRating; }
    public int getReviewCount() { return reviewCount; }
    public void setReviewCount(int reviewCount) { this.reviewCount = reviewCount; }
    public String getCheckInToken() { return checkInToken; }
    public void setCheckInToken(String checkInToken) { this.checkInToken = checkInToken; }
}
