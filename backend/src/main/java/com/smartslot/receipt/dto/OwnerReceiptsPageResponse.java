package com.smartslot.receipt.dto;

import com.smartslot.common.dto.PageResponse;

import java.math.BigDecimal;

public record OwnerReceiptsPageResponse(
        PageResponse<ReceiptResponse> page,
        BigDecimal totalBilled,
        BigDecimal totalCollected,
        BigDecimal pendingBalance,
        long pendingBillsCount
) {
}
