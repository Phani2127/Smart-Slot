package com.smartslot.appointment.controller;

import com.smartslot.appointment.dto.AppointmentHistoryResponse;
import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.dto.RescheduleRequest;
import com.smartslot.appointment.dto.UpdateAppointmentStatusRequest;
import com.smartslot.appointment.dto.WalkInAppointmentRequest;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/owner/appointments")
@Tag(name = "Owner Appointments", description = "View shop appointments, create walk-ins, update statuses, and inspect audit history")
public class OwnerAppointmentController {

    private final AppointmentService appointmentService;

    public OwnerAppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    @GetMapping
    @Operation(summary = "List appointments across shops owned by the current shop owner")
    public PageResponse<AppointmentResponse> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) UUID serviceId,
            @RequestParam(required = false) AppointmentStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return appointmentService.listOwnerAppointments(
                principal.getId(), shopId, employeeId, serviceId, status, from, to,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping("/walk-in")
    @Operation(summary = "Create a walk-in appointment for a registered customer or guest")
    public ResponseEntity<AppointmentResponse> createWalkIn(@AuthenticationPrincipal UserPrincipal principal,
                                                            @Valid @RequestBody WalkInAppointmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(appointmentService.createWalkIn(principal, request));
    }

    @PutMapping("/{id}/reschedule")
    @Operation(summary = "Reschedule an appointment as shop owner")
    public AppointmentResponse reschedule(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID id,
                                          @Valid @RequestBody RescheduleRequest request) {
        return appointmentService.rescheduleByOwner(principal, id, request);
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "Transition a CONFIRMED appointment to COMPLETED, NO_SHOW, or CANCELLED")
    public AppointmentResponse updateStatus(@AuthenticationPrincipal UserPrincipal principal,
                                            @PathVariable UUID id,
                                            @Valid @RequestBody UpdateAppointmentStatusRequest request) {
        return appointmentService.updateStatusByOwnerOrAdmin(principal, id, request);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get immutable status audit history for an appointment")
    public List<AppointmentHistoryResponse> history(@AuthenticationPrincipal UserPrincipal principal,
                                                    @PathVariable UUID id) {
        return appointmentService.getHistoryForOwnerOrAdmin(principal, id);
    }
}
