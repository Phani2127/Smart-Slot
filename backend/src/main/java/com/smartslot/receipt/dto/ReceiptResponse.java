package com.smartslot.receipt.dto;

import com.smartslot.receipt.entity.DiscountType;
import com.smartslot.receipt.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReceiptResponse(
        UUID id,
        String receiptNumber,
        String shareToken,
        UUID appointmentId,
        String bookingReference,
        Instant appointmentStartTime,
        UUID shopId,
        String shopName,
        String shopAddress,
        String shopPhone,
        String shopTimezone,
        String employeeName,
        String customerName,
        String customerEmail,
        String customerPhone,
        List<ReceiptItemResponse> items,
        List<ReceiptPaymentResponse> payments,
        BigDecimal subtotal,
        DiscountType discountType,
        BigDecimal discountValue,
        BigDecimal discountAmount,
        String discountReason,
        BigDecimal additionalChargesTotal,
        BigDecimal totalAmount,
        BigDecimal amountPaid,
        BigDecimal balanceDue,
        PaymentStatus paymentStatus,
        String currency,
        String notes,
        String issuedByName,
        String issuedByRole,
        Instant issuedAt,
        boolean forwardedToOwner,
        Instant forwardedAt,
        Instant sharedAt,
        Instant createdAt
) {
}
