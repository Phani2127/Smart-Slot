package com.smartslot.appointment.controller;

import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.dto.BookAppointmentRequest;
import com.smartslot.appointment.dto.CancelRequest;
import com.smartslot.appointment.dto.RescheduleRequest;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Tag(name = "Customer Appointments", description = "Book, view, cancel, and reschedule appointments")
public class CustomerAppointmentController {

    private final AppointmentService appointmentService;

    public CustomerAppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    @PostMapping("/api/appointments")
    @Operation(summary = "Book an online appointment")
    public ResponseEntity<AppointmentResponse> book(@AuthenticationPrincipal UserPrincipal principal,
                                                    @Valid @RequestBody BookAppointmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(appointmentService.bookOnline(principal, request));
    }

    @GetMapping("/api/customer/appointments")
    @Operation(summary = "List the current customer's appointments")
    public PageResponse<AppointmentResponse> listMine(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) AppointmentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return appointmentService.listCustomerAppointments(
                principal.getId(), status, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @PutMapping("/api/customer/appointments/{id}/cancel")
    @Operation(summary = "Cancel a confirmed appointment (respects shop cancellation cutoff)")
    public AppointmentResponse cancel(@AuthenticationPrincipal UserPrincipal principal,
                                      @PathVariable UUID id,
                                      @Valid @RequestBody(required = false) CancelRequest request) {
        return appointmentService.cancelByCustomer(principal, id, request);
    }

    @PutMapping("/api/customer/appointments/{id}/reschedule")
    @Operation(summary = "Reschedule a confirmed appointment (max 2 reschedules, respects cutoff)")
    public AppointmentResponse reschedule(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID id,
                                          @Valid @RequestBody RescheduleRequest request) {
        return appointmentService.rescheduleByCustomer(principal, id, request);
    }
}
