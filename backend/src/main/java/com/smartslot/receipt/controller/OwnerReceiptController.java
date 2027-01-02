package com.smartslot.receipt.controller;

import com.smartslot.receipt.dto.IssueReceiptRequest;
import com.smartslot.receipt.dto.OwnerReceiptsPageResponse;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.dto.RecordPaymentRequest;
import com.smartslot.receipt.entity.PaymentStatus;
import com.smartslot.receipt.service.ReceiptService;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/owner/receipts")
@Tag(name = "Owner Receipts & Payments", description = "Digital receipts, discounts, extra charges, partial/full payments, and PDF downloads")
public class OwnerReceiptController {

    private final ReceiptService receiptService;

    public OwnerReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    @GetMapping
    @Operation(summary = "List receipts and payment summary KPIs for a shop with optional date range filtering")
    public OwnerReceiptsPageResponse list(@AuthenticationPrincipal UserPrincipal owner,
                                          @RequestParam UUID shopId,
                                          @RequestParam(required = false) PaymentStatus status,
                                          @RequestParam(required = false) String q,
                                          @RequestParam(required = false) String range,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "12") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return receiptService.listOwnerReceipts(
                owner, shopId, status, q, range, from, to, PageRequest.of(Math.max(page, 0), safeSize));
    }

    @GetMapping("/{receiptId}")
    @Operation(summary = "Get a receipt with itemized charges and payment history")
    public ReceiptResponse getById(@AuthenticationPrincipal UserPrincipal owner, @PathVariable UUID receiptId) {
        return receiptService.getByIdForOwner(owner, receiptId);
    }

    @GetMapping("/appointment/{appointmentId}")
    @Operation(summary = "Get receipt for an appointment (returns 204 if not created yet)")
    public ResponseEntity<ReceiptResponse> getByAppointment(@AuthenticationPrincipal UserPrincipal owner,
                                                            @PathVariable UUID appointmentId) {
        return receiptService.getByAppointmentForOwner(owner, appointmentId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/appointment/{appointmentId}/issue")
    @Operation(summary = "Generate/issue or update a digital receipt for a completed appointment")
    public ReceiptResponse issue(@AuthenticationPrincipal UserPrincipal owner,
                                 @PathVariable UUID appointmentId,
                                 @Valid @RequestBody IssueReceiptRequest request) {
        return receiptService.issueForOwner(owner, appointmentId, request);
    }

    @PostMapping("/{receiptId}/payments")
    @Operation(summary = "Record a full or partial follow-up payment on an issued receipt")
    public ReceiptResponse recordPayment(@AuthenticationPrincipal UserPrincipal owner,
                                         @PathVariable UUID receiptId,
                                         @Valid @RequestBody RecordPaymentRequest request) {
        return receiptService.recordPaymentForOwner(owner, receiptId, request);
    }

    @PostMapping("/{receiptId}/share")
    @Operation(summary = "Share receipt with the customer via in-app notification and email")
    public ReceiptResponse share(@AuthenticationPrincipal UserPrincipal owner, @PathVariable UUID receiptId) {
        return receiptService.shareForOwner(owner, receiptId);
    }

    @PostMapping("/{receiptId}/regenerate-share-link")
    @Operation(summary = "Regenerate the public share token for a receipt (revokes any previously shared link)")
    public ReceiptResponse regenerateShareLink(@AuthenticationPrincipal UserPrincipal owner,
                                               @PathVariable UUID receiptId) {
        return receiptService.regenerateShareTokenForOwner(owner, receiptId);
    }

    @GetMapping("/{receiptId}/pdf")
    @Operation(summary = "Download digital receipt as a PDF file")
    public ResponseEntity<byte[]> downloadPdf(@AuthenticationPrincipal UserPrincipal owner, @PathVariable UUID receiptId) {
        ReceiptResponse receipt = receiptService.getByIdForOwner(owner, receiptId);
        byte[] pdf = receiptService.generatePdfInternal(receipt);
        return pdfResponse(pdf, receipt.receiptNumber());
    }

    static ResponseEntity<byte[]> pdfResponse(byte[] pdf, String receiptNumber) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("SmartSlot-" + receiptNumber + ".pdf")
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }
}
