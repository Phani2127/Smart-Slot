package com.smartslot.receipt.dto;

import com.smartslot.receipt.entity.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ReceiptPaymentResponse(
        UUID id,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        String referenceNote,
        String recordedByName,
        String recordedByRole,
        Instant paidAt
) {
}
