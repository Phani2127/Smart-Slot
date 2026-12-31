package com.smartslot.receipt.dto;

import com.smartslot.receipt.entity.ReceiptItemType;

import java.math.BigDecimal;
import java.util.UUID;

public record ReceiptItemResponse(
        UUID id,
        ReceiptItemType itemType,
        String label,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal
) {
}
