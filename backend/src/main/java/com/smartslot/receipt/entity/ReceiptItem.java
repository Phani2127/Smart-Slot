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
import java.util.UUID;

@Entity
@Table(name = "receipt_items")
public class ReceiptItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receipt_id", nullable = false)
    private Receipt receipt;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 20)
    private ReceiptItemType itemType;

    @Column(nullable = false, length = 160)
    private String label;

    @Column(nullable = false)
    private int quantity = 1;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "line_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal lineTotal;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    protected ReceiptItem() {
    }

    public ReceiptItem(Receipt receipt,
                       ReceiptItemType itemType,
                       String label,
                       int quantity,
                       BigDecimal unitPrice,
                       BigDecimal lineTotal,
                       int sortOrder) {
        this.receipt = receipt;
        this.itemType = itemType;
        this.label = label;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.lineTotal = lineTotal;
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public Receipt getReceipt() { return receipt; }
    public ReceiptItemType getItemType() { return itemType; }
    public String getLabel() { return label; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public int getSortOrder() { return sortOrder; }
}
