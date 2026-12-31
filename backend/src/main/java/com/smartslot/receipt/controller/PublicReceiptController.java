package com.smartslot.receipt.controller;

import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.service.ReceiptService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/receipts/public")
@Tag(name = "Public Shared Receipts", description = "Shareable read-only digital receipt view and PDF download via opaque token")
public class PublicReceiptController {

    private final ReceiptService receiptService;

    public PublicReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    @GetMapping("/{shareToken}")
    @Operation(summary = "Get a shared digital receipt by its opaque share token")
    public ReceiptResponse getByShareToken(@PathVariable String shareToken) {
        return receiptService.getPublicByShareToken(shareToken);
    }

    @GetMapping("/{shareToken}/pdf")
    @Operation(summary = "Download a shared digital receipt as PDF")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable String shareToken) {
        ReceiptResponse receipt = receiptService.getPublicByShareToken(shareToken);
        byte[] pdf = receiptService.generatePdfInternal(receipt);
        return OwnerReceiptController.pdfResponse(pdf, receipt.receiptNumber());
    }
}
