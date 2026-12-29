package com.smartslot.availability.controller;

import com.smartslot.availability.dto.AvailabilityResponse;
import com.smartslot.availability.service.AvailabilityConfigService;
import com.smartslot.exception.BadRequestException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/shops")
@Tag(name = "Public Availability", description = "Real-time available booking slots")
public class PublicAvailabilityController {

    private final AvailabilityConfigService availabilityConfigService;

    public PublicAvailabilityController(AvailabilityConfigService availabilityConfigService) {
        this.availabilityConfigService = availabilityConfigService;
    }

    @GetMapping("/{id}/availability")
    @Operation(summary = "Get available time slots for a shop, one or more services, date, and optional employee")
    public AvailabilityResponse getAvailability(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID serviceId,
            @RequestParam(required = false) List<UUID> serviceIds,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        List<UUID> resolved = (serviceIds != null && !serviceIds.isEmpty())
                ? serviceIds
                : (serviceId != null ? List.of(serviceId) : List.of());
        if (resolved.isEmpty()) {
            throw new BadRequestException("At least one serviceId is required");
        }
        return availabilityConfigService.getPublicAvailability(id, resolved, employeeId, date);
    }
}
