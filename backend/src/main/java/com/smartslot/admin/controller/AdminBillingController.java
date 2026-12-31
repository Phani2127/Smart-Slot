package com.smartslot.admin.controller;

import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.dto.UpdateAppointmentStatusRequest;
import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.receipt.dto.IssueReceiptRequest;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.dto.RecordPaymentRequest;
import com.smartslot.receipt.repository.ReceiptRepository;
import com.smartslot.receipt.service.ReceiptService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin Billing & Appointments", description = "Admin actions to complete appointments and generate/manage digital receipts")
public class AdminBillingController {

    public record CompleteAndBillResponse(AppointmentResponse appointment, ReceiptResponse receipt) {
    }

    private final AppointmentService appointmentService;
    private final AppointmentRepository appointmentRepository;
    private final ReceiptService receiptService;
    private final ReceiptRepository receiptRepository;
    private final UserService userService;

    public AdminBillingController(AppointmentService appointmentService,
                                  AppointmentRepository appointmentRepository,
                                  ReceiptService receiptService,
                                  ReceiptRepository receiptRepository,
                                  UserService userService) {
        this.appointmentService = appointmentService;
        this.appointmentRepository = appointmentRepository;
        this.receiptService = receiptService;
        this.receiptRepository = receiptRepository;
        this.userService = userService;
    }

    @PutMapping("/appointments/{appointmentId}/status")
    @Operation(summary = "Update appointment status as Admin (allows COMPLETED before start time)")
    public AppointmentResponse updateStatus(@AuthenticationPrincipal UserPrincipal admin,
                                            @PathVariable UUID appointmentId,
                                            @Valid @RequestBody UpdateAppointmentStatusRequest request) {
        return appointmentService.updateStatusByOwnerOrAdmin(admin, appointmentId, request);
    }

    @PostMapping("/appointments/{appointmentId}/complete-and-bill")
    @Transactional
    @Operation(summary = "Complete an appointment (if still confirmed) AND immediately generate/issue its digital receipt")
    public CompleteAndBillResponse completeAndBill(@AuthenticationPrincipal UserPrincipal admin,
                                                   @PathVariable UUID appointmentId,
                                                   @Valid @RequestBody IssueReceiptRequest request) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));

        AppointmentResponse apptRes;
        if (appt.getStatus() == AppointmentStatus.CONFIRMED) {
            apptRes = appointmentService.updateStatusByOwnerOrAdmin(
                    admin, appointmentId, new UpdateAppointmentStatusRequest(AppointmentStatus.COMPLETED, "Completed & billed by Admin"));
            appt = appointmentRepository.findById(appointmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        } else {
            apptRes = appointmentService.toResponse(appt);
        }

        String adminName = userService.findByIdOrThrow(admin.getId()).getFullName();
        ReceiptResponse receipt = receiptService.issueOrUpdateReceipt(appt, request, adminName, "ADMIN");
        return new CompleteAndBillResponse(apptRes, receipt);
    }

    @GetMapping("/receipts/appointment/{appointmentId}")
    @Operation(summary = "Get receipt for an appointment as Admin (204 if none exists)")
    public ResponseEntity<ReceiptResponse> getByAppointment(@AuthenticationPrincipal UserPrincipal admin,
                                                            @PathVariable UUID appointmentId) {
        return receiptService.getByAppointmentForOwner(admin, appointmentId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/receipts/appointment/{appointmentId}/issue")
    @Operation(summary = "Generate/issue or update a receipt for a completed appointment as Admin")
    public ReceiptResponse issue(@AuthenticationPrincipal UserPrincipal admin,
                                 @PathVariable UUID appointmentId,
                                 @Valid @RequestBody IssueReceiptRequest request) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        String adminName = userService.findByIdOrThrow(admin.getId()).getFullName();
        return receiptService.issueOrUpdateReceipt(appt, request, adminName, "ADMIN");
    }

    @PostMapping("/receipts/{receiptId}/payments")
    @Operation(summary = "Record a follow-up payment on an issued receipt as Admin")
    public ReceiptResponse recordPayment(@AuthenticationPrincipal UserPrincipal admin,
                                         @PathVariable UUID receiptId,
                                         @Valid @RequestBody RecordPaymentRequest request) {
        var receipt = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        String adminName = userService.findByIdOrThrow(admin.getId()).getFullName();
        return receiptService.recordPaymentInternal(receipt, request, adminName, "ADMIN");
    }

    @PostMapping("/receipts/{receiptId}/share")
    @Operation(summary = "Share receipt with the customer as Admin")
    public ReceiptResponse share(@AuthenticationPrincipal UserPrincipal admin, @PathVariable UUID receiptId) {
        return receiptService.shareForOwner(admin, receiptId);
    }

    @GetMapping("/receipts/{receiptId}/pdf")
    @Operation(summary = "Download digital receipt PDF as Admin")
    public ResponseEntity<byte[]> downloadPdf(@AuthenticationPrincipal UserPrincipal admin, @PathVariable UUID receiptId) {
        ReceiptResponse receipt = receiptService.getByIdForOwner(admin, receiptId);
        byte[] pdf = receiptService.generatePdfInternal(receipt);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("SmartSlot-" + receipt.receiptNumber() + ".pdf")
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }
}
