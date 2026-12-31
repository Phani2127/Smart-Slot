package com.smartslot.staffportal.controller;

import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.common.dto.MessageResponse;
import com.smartslot.config.AppProperties;
import com.smartslot.receipt.dto.IssueReceiptRequest;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.staffportal.dto.StaffAppointmentActionRequest;
import com.smartslot.staffportal.dto.StaffAppointmentsResponse;
import com.smartslot.staffportal.dto.StaffCompleteAndBillResponse;
import com.smartslot.staffportal.dto.StaffOtpSendResponse;
import com.smartslot.staffportal.dto.StaffOtpVerifyRequest;
import com.smartslot.staffportal.dto.StaffPortalInfoResponse;
import com.smartslot.staffportal.service.StaffPortalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/staff/{token}")
@Tag(name = "Staff Portal (OTP)", description = "Passwordless OTP-protected employee queue strictly scoped to one staff member")
public class StaffPortalController {

    public static final String STAFF_COOKIE_NAME = "smartslot_staff_token";

    private final StaffPortalService staffPortalService;
    private final AppProperties properties;

    public StaffPortalController(StaffPortalService staffPortalService, AppProperties properties) {
        this.staffPortalService = staffPortalService;
        this.properties = properties;
    }

    @GetMapping
    @Operation(summary = "Get basic employee & shop info for a staff portal link (no private appointments exposed)")
    public StaffPortalInfoResponse getInfo(@PathVariable String token, HttpServletRequest request) {
        return staffPortalService.getPortalInfo(token, extractCookie(request));
    }

    @PostMapping("/otp/send")
    @Operation(summary = "Generate a 6-digit OTP and email it to both the employee (if set) and the shop owner")
    public StaffOtpSendResponse sendOtp(@PathVariable String token) {
        return staffPortalService.sendOtp(token);
    }

    @PostMapping("/otp/verify")
    @Operation(summary = "Verify the 6-digit OTP and start an HttpOnly scoped staff session")
    public MessageResponse verifyOtp(@PathVariable String token,
                                     @Valid @RequestBody StaffOtpVerifyRequest request,
                                     HttpServletResponse response) {
        String rawSession = staffPortalService.verifyOtp(token, request.otp());
        addStaffCookie(response, rawSession, Duration.ofHours(StaffPortalService.SESSION_TTL_HOURS));
        return new MessageResponse("Verified! Welcome to your queue.");
    }

    @PostMapping("/logout")
    @Operation(summary = "Sign out of the staff portal session")
    public MessageResponse logout(@PathVariable String token,
                                  HttpServletRequest request,
                                  HttpServletResponse response) {
        staffPortalService.logout(extractCookie(request));
        addStaffCookie(response, "", Duration.ZERO);
        return new MessageResponse("Signed out successfully");
    }

    @GetMapping("/appointments")
    @Operation(summary = "List ONLY this employee's upcoming and past (completed/cancelled/no-show) appointments")
    public StaffAppointmentsResponse listAppointments(@PathVariable String token, HttpServletRequest request) {
        return staffPortalService.listMyAppointments(token, extractCookie(request));
    }

    @PostMapping("/appointments/{appointmentId}/complete")
    @Operation(summary = "Mark one of this employee's assigned appointments as COMPLETED and forward to shop owner for billing")
    public AppointmentResponse complete(@PathVariable String token,
                                        @PathVariable UUID appointmentId,
                                        @Valid @RequestBody(required = false) StaffAppointmentActionRequest body,
                                        HttpServletRequest request) {
        return staffPortalService.completeAppointment(
                token, extractCookie(request), appointmentId, body != null ? body.note() : null);
    }

    @PostMapping("/appointments/{appointmentId}/complete-and-bill")
    @Operation(summary = "Complete an assigned appointment AND immediately generate/issue its digital receipt")
    public StaffCompleteAndBillResponse completeAndBill(@PathVariable String token,
                                                        @PathVariable UUID appointmentId,
                                                        @Valid @RequestBody IssueReceiptRequest receiptRequest,
                                                        HttpServletRequest request) {
        return staffPortalService.completeAndBillAppointment(
                token, extractCookie(request), appointmentId, receiptRequest);
    }

    @GetMapping("/appointments/{appointmentId}/receipt")
    @Operation(summary = "View digital receipt for one of this employee's appointments")
    public ReceiptResponse getReceipt(@PathVariable String token,
                                      @PathVariable UUID appointmentId,
                                      HttpServletRequest request) {
        return staffPortalService.getAppointmentReceipt(token, extractCookie(request), appointmentId);
    }

    @GetMapping("/appointments/{appointmentId}/receipt/pdf")
    @Operation(summary = "Download digital receipt PDF for one of this employee's appointments")
    public ResponseEntity<byte[]> downloadReceiptPdf(@PathVariable String token,
                                                     @PathVariable UUID appointmentId,
                                                     HttpServletRequest request) {
        ReceiptResponse receipt = staffPortalService.getAppointmentReceipt(token, extractCookie(request), appointmentId);
        byte[] pdf = staffPortalService.getAppointmentReceiptPdf(token, extractCookie(request), appointmentId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("SmartSlot-" + receipt.receiptNumber() + ".pdf")
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }

    @PostMapping("/appointments/{appointmentId}/cancel")
    @Operation(summary = "Cancel one of this employee's assigned appointments (e.g. customer did not arrive)")
    public AppointmentResponse cancel(@PathVariable String token,
                                      @PathVariable UUID appointmentId,
                                      @Valid @RequestBody(required = false) StaffAppointmentActionRequest body,
                                      HttpServletRequest request) {
        return staffPortalService.cancelAppointment(
                token, extractCookie(request), appointmentId, body != null ? body.note() : null);
    }

    private String extractCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie c : cookies) {
            if (STAFF_COOKIE_NAME.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    private void addStaffCookie(HttpServletResponse response, String value, Duration maxAge) {
        boolean secure = properties.jwt() != null && properties.jwt().cookieSecure();
        String sameSite = properties.jwt() != null && properties.jwt().cookieSameSite() != null
                ? properties.jwt().cookieSameSite() : "Lax";
        ResponseCookie cookie = ResponseCookie.from(STAFF_COOKIE_NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/api/staff")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
