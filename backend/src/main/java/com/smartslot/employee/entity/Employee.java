package com.smartslot.employee.entity;

import com.smartslot.common.entity.BaseEntity;
import com.smartslot.shop.entity.Shop;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "employees")
public class Employee extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "title", length = 80)
    private String title;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "avatar_url", length = 512)
    private String avatarUrl;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "portal_token", nullable = false, unique = true, length = 64)
    private String portalToken;

    protected Employee() {
    }

    public Employee(Shop shop, String fullName, String title, String phone, String email) {
        this.shop = shop;
        this.fullName = fullName;
        this.title = title;
        this.phone = phone;
        this.email = email;
        this.active = true;
        this.portalToken = generatePortalToken();
    }

    @jakarta.persistence.PrePersist
    protected void ensurePortalToken() {
        if (this.portalToken == null || this.portalToken.isBlank()) {
            this.portalToken = generatePortalToken();
        }
    }

    public static String generatePortalToken() {
        return com.smartslot.common.util.TokenHashUtil.generateOpaqueToken(24);
    }

    public Shop getShop() { return shop; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public String getPortalToken() { return portalToken; }
    public void setPortalToken(String portalToken) { this.portalToken = portalToken; }
}
