package com.smartslot.admin.entity;

import com.smartslot.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Singleton entity (id = 1) holding platform-wide admin settings.
 */
@Entity
@Table(name = "platform_settings")
public class PlatformSetting {

    public static final short SINGLETON_ID = 1;

    @Id
    @Column(name = "id", nullable = false)
    private Short id = SINGLETON_ID;

    @Column(name = "ai_dashboard_enabled", nullable = false)
    private boolean aiDashboardEnabled = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected PlatformSetting() {
    }

    public PlatformSetting(boolean aiDashboardEnabled) {
        this.id = SINGLETON_ID;
        this.aiDashboardEnabled = aiDashboardEnabled;
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Short getId() {
        return id;
    }

    public boolean isAiDashboardEnabled() {
        return aiDashboardEnabled;
    }

    public void setAiDashboardEnabled(boolean aiDashboardEnabled) {
        this.aiDashboardEnabled = aiDashboardEnabled;
    }

    public User getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(User updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
