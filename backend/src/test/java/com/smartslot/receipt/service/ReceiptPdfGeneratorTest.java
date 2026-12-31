package com.smartslot.receipt.service;

import com.smartslot.receipt.dto.ReceiptItemResponse;
import com.smartslot.receipt.dto.ReceiptPaymentResponse;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.entity.DiscountType;
import com.smartslot.receipt.entity.PaymentMethod;
import com.smartslot.receipt.entity.PaymentStatus;
import com.smartslot.receipt.entity.ReceiptItemType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReceiptPdfGeneratorTest {

    @Test
    void generatesValidPdfHeaderAndFooterWithReceiptContent() {
        ReceiptPdfGenerator generator = new ReceiptPdfGenerator();
        ReceiptResponse sample = new ReceiptResponse(
                UUID.randomUUID(),
                "RCP-20261229-ABC123",
                "tok123",
                UUID.randomUUID(),
                "BK1234",
                Instant.parse("2026-12-29T10:00:00Z"),
                UUID.randomUUID(),
                "Naveen Hair Styles",
                "MG Road, Bengaluru",
                "+91 98765 43210",
                "Asia/Kolkata",
                "Arjun",
                "Rahul Kumar",
                "rahul@example.com",
                "+91 99999 00000",
                List.of(
                        new ReceiptItemResponse(UUID.randomUUID(), ReceiptItemType.SERVICE, "Haircut & Styling", 1,
                                new BigDecimal("500.00"), new BigDecimal("500.00")),
                        new ReceiptItemResponse(UUID.randomUUID(), ReceiptItemType.CHARGE, "Hair Serum", 1,
                                new BigDecimal("150.00"), new BigDecimal("150.00"))
                ),
                List.of(
                        new ReceiptPaymentResponse(UUID.randomUUID(), new BigDecimal("300.00"), PaymentMethod.UPI,
                                "UPI-TXN-9988", "Arjun", "EMPLOYEE", Instant.parse("2026-12-29T10:45:00Z"))
                ),
                new BigDecimal("500.00"),
                DiscountType.PERCENT,
                new BigDecimal("10.00"),
                new BigDecimal("65.00"),
                "Festive 10%",
                new BigDecimal("150.00"),
                new BigDecimal("585.00"),
                new BigDecimal("300.00"),
                new BigDecimal("285.00"),
                PaymentStatus.PARTIALLY_PAID,
                "INR",
                "Thank you for visiting!",
                "Arjun",
                "EMPLOYEE",
                Instant.parse("2026-12-29T10:45:00Z"),
                false,
                null,
                Instant.parse("2026-12-29T10:45:00Z"),
                Instant.parse("2026-12-29T10:45:00Z")
        );

        byte[] pdf = generator.generate(sample);
        String ascii = new String(pdf, StandardCharsets.ISO_8859_1);

        assertTrue(ascii.startsWith("%PDF-1.4"), "PDF must start with %PDF-1.4 header");
        assertTrue(ascii.contains("%%EOF"), "PDF must end with %%EOF");
        assertTrue(ascii.contains("RCP-20261229-ABC123"), "PDF must include receipt number");
        assertTrue(ascii.contains("Haircut & Styling"), "PDF must include service line item");
        assertTrue(ascii.contains("PARTIAL PAID"), "PDF must include payment status badge");
        assertTrue(ascii.contains("Rs. 585.00"), "PDF must include formatted grand total");
    }
}
