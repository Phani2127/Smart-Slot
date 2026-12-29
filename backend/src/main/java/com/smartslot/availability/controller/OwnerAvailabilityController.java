package com.smartslot.availability.controller;

import com.smartslot.availability.dto.BlockedTimeRequest;
import com.smartslot.availability.dto.BlockedTimeResponse;
import com.smartslot.availability.dto.BreakRequest;
import com.smartslot.availability.dto.BreakResponse;
import com.smartslot.availability.dto.EmployeeWorkingHoursEntryRequest;
import com.smartslot.availability.dto.EmployeeWorkingHoursResponse;
import com.smartslot.availability.dto.HolidayRequest;
import com.smartslot.availability.dto.HolidayResponse;
import com.smartslot.availability.dto.ShopWorkingHoursResponse;
import com.smartslot.availability.dto.WorkingHoursEntryRequest;
import com.smartslot.availability.service.AvailabilityConfigService;
import com.smartslot.common.dto.MessageResponse;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/owner/shops/{shopId}")
@Tag(name = "Owner Availability", description = "Configure working hours, breaks, holidays, and blocked times")
public class OwnerAvailabilityController {

    private final AvailabilityConfigService availabilityConfigService;

    public OwnerAvailabilityController(AvailabilityConfigService availabilityConfigService) {
        this.availabilityConfigService = availabilityConfigService;
    }

    // --- Shop working hours ---

    @GetMapping("/working-hours")
    @Operation(summary = "Get shop weekly working hours")
    public List<ShopWorkingHoursResponse> getShopWorkingHours(@AuthenticationPrincipal UserPrincipal principal,
                                                              @PathVariable UUID shopId) {
        return availabilityConfigService.getShopWorkingHours(principal, shopId);
    }

    @PutMapping("/working-hours")
    @Operation(summary = "Upsert shop weekly working hours")
    public List<ShopWorkingHoursResponse> saveShopWorkingHours(@AuthenticationPrincipal UserPrincipal principal,
                                                               @PathVariable UUID shopId,
                                                               @Valid @RequestBody List<WorkingHoursEntryRequest> requests) {
        return availabilityConfigService.saveShopWorkingHours(principal, shopId, requests);
    }

    // --- Shop breaks ---

    @GetMapping("/breaks")
    @Operation(summary = "List recurring shop breaks")
    public List<BreakResponse> getShopBreaks(@AuthenticationPrincipal UserPrincipal principal,
                                             @PathVariable UUID shopId) {
        return availabilityConfigService.getShopBreaks(principal, shopId);
    }

    @PostMapping("/breaks")
    @Operation(summary = "Add a recurring shop break")
    public ResponseEntity<BreakResponse> addShopBreak(@AuthenticationPrincipal UserPrincipal principal,
                                                      @PathVariable UUID shopId,
                                                      @Valid @RequestBody BreakRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(availabilityConfigService.addShopBreak(principal, shopId, request));
    }

    @DeleteMapping("/breaks/{breakId}")
    @Operation(summary = "Delete a recurring shop break")
    public MessageResponse deleteShopBreak(@AuthenticationPrincipal UserPrincipal principal,
                                           @PathVariable UUID shopId,
                                           @PathVariable UUID breakId) {
        availabilityConfigService.deleteShopBreak(principal, shopId, breakId);
        return new MessageResponse("Shop break deleted");
    }

    // --- Shop holidays ---

    @GetMapping("/holidays")
    @Operation(summary = "List shop holidays")
    public List<HolidayResponse> getShopHolidays(@AuthenticationPrincipal UserPrincipal principal,
                                                 @PathVariable UUID shopId) {
        return availabilityConfigService.getShopHolidays(principal, shopId);
    }

    @PostMapping("/holidays")
    @Operation(summary = "Add a shop holiday")
    public ResponseEntity<HolidayResponse> addShopHoliday(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable UUID shopId,
                                                          @Valid @RequestBody HolidayRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(availabilityConfigService.addShopHoliday(principal, shopId, request));
    }

    @DeleteMapping("/holidays/{holidayId}")
    @Operation(summary = "Delete a shop holiday")
    public MessageResponse deleteShopHoliday(@AuthenticationPrincipal UserPrincipal principal,
                                             @PathVariable UUID shopId,
                                             @PathVariable UUID holidayId) {
        availabilityConfigService.deleteShopHoliday(principal, shopId, holidayId);
        return new MessageResponse("Shop holiday deleted");
    }

    // --- Blocked times ---

    @GetMapping("/blocked-times")
    @Operation(summary = "List one-off blocked times for a shop")
    public List<BlockedTimeResponse> getBlockedTimes(@AuthenticationPrincipal UserPrincipal principal,
                                                     @PathVariable UUID shopId) {
        return availabilityConfigService.getBlockedTimes(principal, shopId);
    }

    @PostMapping("/blocked-times")
    @Operation(summary = "Block a UTC time range for the whole shop or a specific employee")
    public ResponseEntity<BlockedTimeResponse> addBlockedTime(@AuthenticationPrincipal UserPrincipal principal,
                                                              @PathVariable UUID shopId,
                                                              @Valid @RequestBody BlockedTimeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(availabilityConfigService.addBlockedTime(principal, shopId, request));
    }

    @DeleteMapping("/blocked-times/{blockedTimeId}")
    @Operation(summary = "Delete a blocked time entry")
    public MessageResponse deleteBlockedTime(@AuthenticationPrincipal UserPrincipal principal,
                                             @PathVariable UUID shopId,
                                             @PathVariable UUID blockedTimeId) {
        availabilityConfigService.deleteBlockedTime(principal, shopId, blockedTimeId);
        return new MessageResponse("Blocked time deleted");
    }

    // --- Employee working hours ---

    @GetMapping("/employees/{empId}/working-hours")
    @Operation(summary = "Get employee weekly working hours")
    public List<EmployeeWorkingHoursResponse> getEmployeeWorkingHours(@AuthenticationPrincipal UserPrincipal principal,
                                                                      @PathVariable UUID shopId,
                                                                      @PathVariable UUID empId) {
        return availabilityConfigService.getEmployeeWorkingHours(principal, shopId, empId);
    }

    @PutMapping("/employees/{empId}/working-hours")
    @Operation(summary = "Upsert employee weekly working hours")
    public List<EmployeeWorkingHoursResponse> saveEmployeeWorkingHours(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID shopId,
            @PathVariable UUID empId,
            @Valid @RequestBody List<EmployeeWorkingHoursEntryRequest> requests) {
        return availabilityConfigService.saveEmployeeWorkingHours(principal, shopId, empId, requests);
    }

    // --- Employee breaks ---

    @GetMapping("/employees/{empId}/breaks")
    @Operation(summary = "List recurring employee breaks")
    public List<BreakResponse> getEmployeeBreaks(@AuthenticationPrincipal UserPrincipal principal,
                                                 @PathVariable UUID shopId,
                                                 @PathVariable UUID empId) {
        return availabilityConfigService.getEmployeeBreaks(principal, shopId, empId);
    }

    @PostMapping("/employees/{empId}/breaks")
    @Operation(summary = "Add a recurring employee break")
    public ResponseEntity<BreakResponse> addEmployeeBreak(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable UUID shopId,
                                                          @PathVariable UUID empId,
                                                          @Valid @RequestBody BreakRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(availabilityConfigService.addEmployeeBreak(principal, shopId, empId, request));
    }

    @DeleteMapping("/employees/{empId}/breaks/{breakId}")
    @Operation(summary = "Delete a recurring employee break")
    public MessageResponse deleteEmployeeBreak(@AuthenticationPrincipal UserPrincipal principal,
                                               @PathVariable UUID shopId,
                                               @PathVariable UUID empId,
                                               @PathVariable UUID breakId) {
        availabilityConfigService.deleteEmployeeBreak(principal, shopId, empId, breakId);
        return new MessageResponse("Employee break deleted");
    }

    // --- Employee holidays ---

    @GetMapping("/employees/{empId}/holidays")
    @Operation(summary = "List employee holidays")
    public List<HolidayResponse> getEmployeeHolidays(@AuthenticationPrincipal UserPrincipal principal,
                                                     @PathVariable UUID shopId,
                                                     @PathVariable UUID empId) {
        return availabilityConfigService.getEmployeeHolidays(principal, shopId, empId);
    }

    @PostMapping("/employees/{empId}/holidays")
    @Operation(summary = "Add an employee holiday")
    public ResponseEntity<HolidayResponse> addEmployeeHoliday(@AuthenticationPrincipal UserPrincipal principal,
                                                              @PathVariable UUID shopId,
                                                              @PathVariable UUID empId,
                                                              @Valid @RequestBody HolidayRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(availabilityConfigService.addEmployeeHoliday(principal, shopId, empId, request));
    }

    @DeleteMapping("/employees/{empId}/holidays/{holidayId}")
    @Operation(summary = "Delete an employee holiday")
    public MessageResponse deleteEmployeeHoliday(@AuthenticationPrincipal UserPrincipal principal,
                                                 @PathVariable UUID shopId,
                                                 @PathVariable UUID empId,
                                                 @PathVariable UUID holidayId) {
        availabilityConfigService.deleteEmployeeHoliday(principal, shopId, empId, holidayId);
        return new MessageResponse("Employee holiday deleted");
    }
}
