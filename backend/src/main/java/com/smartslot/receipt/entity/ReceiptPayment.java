package com.smartslot.receipt.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "receipt_payments")
public class ReceiptPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receipt_id", nullable = false)
    private Receipt receipt;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "reference_note", length = 160)
    private String referenceNote;

    @Column(name = "recorded_by_name", length = 150)
    private String recordedByName;

    @Column(name = "recorded_by_role", length = 20)
    private String recordedByRole;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    protected ReceiptPayment() {
    }

    public ReceiptPayment(Receipt receipt,
                          BigDecimal amount,
                          PaymentMethod paymentMethod,
                          String referenceNote,
                          String recordedByName,
                          String recordedByRole,
                          Instant paidAt) {
        this.receipt = receipt;
        this.amount = amount;
        this.paymentMethod = paymentMethod;
        this.referenceNote = referenceNote;
        this.recordedByName = recordedByName;
        this.recordedByRole = recordedByRole;
        this.paidAt = paidAt != null ? paidAt : Instant.now();
    }

    public UUID getId() { return id; }
    public Receipt getReceipt() { return receipt; }
    public BigDecimal getAmount() { return amount; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public String getReferenceNote() { return referenceNote; }
    public String getRecordedByName() { return recordedByName; }
    public String getRecordedByRole() { return recordedByRole; }
    public Instant getPaidAt() { return paidAt; }
}
