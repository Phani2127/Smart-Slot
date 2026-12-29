package com.smartslot.review.entity;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.common.entity.BaseEntity;
import com.smartslot.shop.entity.Shop;
import com.smartslot.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "reviews")
public class Review extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @Column(name = "rating", nullable = false)
    private short rating;

    @Column(name = "comment")
    private String comment;

    @Column(name = "owner_reply")
    private String ownerReply;

    @Column(name = "owner_replied_at")
    private Instant ownerRepliedAt;

    @Column(name = "is_visible", nullable = false)
    private boolean visible = true;

    protected Review() {
    }

    public Review(Appointment appointment, Shop shop, User customer, int rating, String comment) {
        this.appointment = appointment;
        this.shop = shop;
        this.customer = customer;
        this.rating = (short) rating;
        this.comment = comment;
        this.visible = true;
    }

    public Appointment getAppointment() { return appointment; }
    public Shop getShop() { return shop; }
    public User getCustomer() { return customer; }
    public int getRating() { return rating; }
    public void setRating(int rating) { this.rating = (short) rating; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public String getOwnerReply() { return ownerReply; }
    public void setOwnerReply(String ownerReply) { this.ownerReply = ownerReply; }
    public Instant getOwnerRepliedAt() { return ownerRepliedAt; }
    public void setOwnerRepliedAt(Instant ownerRepliedAt) { this.ownerRepliedAt = ownerRepliedAt; }
    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }
}
