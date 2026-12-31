package com.smartslot.receipt.controller;

import com.smartslot.common.dto.PageResponse;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.service.ReceiptService;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/customer/receipts")
@Tag(name = "Customer Receipts", description = "View and download digital receipts for your appointments")
public class CustomerReceiptController {

    private final ReceiptService receiptService;

    public CustomerReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    @GetMapping
    @Operation(summary = "List the logged-in customer's digital receipts")
    public PageResponse<ReceiptResponse> list(@AuthenticationPrincipal UserPrincipal customer,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        return receiptService.listCustomerReceipts(customer, PageRequest.of(Math.max(page, 0), safeSize));
    }

    @GetMapping("/{receiptId}")
    @Operation(summary = "Get a customer's receipt details")
    public ReceiptResponse getById(@AuthenticationPrincipal UserPrincipal customer, @PathVariable UUID receiptId) {
        return receiptService.getByIdForCustomer(customer, receiptId);
    }

    @GetMapping("/appointment/{appointmentId}")
    @Operation(summary = "Get receipt for one of the customer's appointments (204 if not generated yet)")
    public ResponseEntity<ReceiptResponse> getByAppointment(@AuthenticationPrincipal UserPrincipal customer,
                                                            @PathVariable UUID appointmentId) {
        return receiptService.getByAppointmentForCustomer(customer, appointmentId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{receiptId}/pdf")
    @Operation(summary = "Download digital receipt as PDF")
    public ResponseEntity<byte[]> downloadPdf(@AuthenticationPrincipal UserPrincipal customer, @PathVariable UUID receiptId) {
        ReceiptResponse receipt = receiptService.getByIdForCustomer(customer, receiptId);
        byte[] pdf = receiptService.generatePdfInternal(receipt);
        return OwnerReceiptController.pdfResponse(pdf, receipt.receiptNumber());
    }
}
