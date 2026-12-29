package com.smartslot.checkin.controller;

import com.smartslot.checkin.dto.CheckInAppointmentResponse;
import com.smartslot.checkin.dto.CheckInShopInfoResponse;
import com.smartslot.checkin.dto.ConfirmCheckInRequest;
import com.smartslot.checkin.service.CheckInService;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/check-in")
@Tag(name = "QR Check-In", description = "Permanent shop QR code preview and customer self check-in")
public class CheckInController {

    private final CheckInService checkInService;

    public CheckInController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @GetMapping("/{token}")
    @Operation(summary = "Get public shop details for a permanent check-in QR code")
    public CheckInShopInfoResponse getShopInfo(@PathVariable String token) {
        return checkInService.getShopByToken(token);
    }

    @GetMapping("/{token}/appointments")
    @Operation(summary = "List the logged-in customer's eligible confirmed appointments for QR check-in")
    public List<CheckInAppointmentResponse> getEligibleAppointments(
            @PathVariable String token,
            @AuthenticationPrincipal UserPrincipal principal) {
        return checkInService.listEligibleAppointments(token, principal.getId());
    }

    @PostMapping("/{token}/confirm")
    @Operation(summary = "Confirm customer check-in via shop QR code and notify the shop owner in real time")
    public CheckInAppointmentResponse confirmCheckIn(
            @PathVariable String token,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ConfirmCheckInRequest request) {
        return checkInService.confirmCheckIn(token, principal, request.appointmentId());
    }
}
