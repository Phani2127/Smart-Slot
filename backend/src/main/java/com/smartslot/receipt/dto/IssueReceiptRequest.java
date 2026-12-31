package com.smartslot.receipt.dto;

import com.smartslot.receipt.entity.DiscountType;
import com.smartslot.receipt.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record IssueReceiptRequest(
        DiscountType discountType,
        @DecimalMin(value = "0.00", message = "Discount cannot be negative")
        BigDecimal discountValue,
        @Size(max = 200, message = "Discount reason cannot exceed 200 characters")
        String discountReason,
        @Valid
        List<AdditionalChargeInput> additionalCharges,
        @DecimalMin(value = "0.00", message = "Payment amount cannot be negative")
        BigDecimal initialPaymentAmount,
        PaymentMethod paymentMethod,
        @Size(max = 160, message = "Payment reference cannot exceed 160 characters")
        String paymentReference,
        @Size(max = 500, message = "Notes cannot exceed 500 characters")
        String notes,
        Boolean shareWithCustomer
) {
}
