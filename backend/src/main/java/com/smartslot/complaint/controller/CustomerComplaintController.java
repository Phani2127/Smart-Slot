package com.smartslot.complaint.controller;

import com.smartslot.complaint.dto.ComplaintResponse;
import com.smartslot.complaint.dto.CreateComplaintRequest;
import com.smartslot.complaint.service.ComplaintService;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/complaints")
@Tag(name = "Customer Complaints", description = "Report issues with shops for admin review")
public class CustomerComplaintController {

    private final ComplaintService complaintService;

    public CustomerComplaintController(ComplaintService complaintService) {
        this.complaintService = complaintService;
    }

    @PostMapping
    @Operation(summary = "Submit a complaint about a shop")
    public ResponseEntity<ComplaintResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                    @Valid @RequestBody CreateComplaintRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(complaintService.createComplaint(principal, request));
    }
}
