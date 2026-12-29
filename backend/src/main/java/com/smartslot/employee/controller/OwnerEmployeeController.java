package com.smartslot.employee.controller;

import com.smartslot.common.dto.MessageResponse;
import com.smartslot.employee.dto.AssignServiceRequest;
import com.smartslot.employee.dto.EmployeeRequest;
import com.smartslot.employee.dto.EmployeeResponse;
import com.smartslot.employee.service.EmployeeService;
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
@RequestMapping("/api/owner/shops/{shopId}/employees")
@Tag(name = "Owner Employees", description = "Manage staff members and their assigned services")
public class OwnerEmployeeController {

    private final EmployeeService employeeService;

    public OwnerEmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    @Operation(summary = "List all employees for an owned shop")
    public List<EmployeeResponse> list(@AuthenticationPrincipal UserPrincipal principal,
                                       @PathVariable UUID shopId) {
        return employeeService.listOwnerByShop(principal, shopId);
    }

    @PostMapping
    @Operation(summary = "Create a new employee in an owned shop")
    public ResponseEntity<EmployeeResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                   @PathVariable UUID shopId,
                                                   @Valid @RequestBody EmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(employeeService.create(principal, shopId, request));
    }

    @PutMapping("/{employeeId}")
    @Operation(summary = "Update an employee in an owned shop")
    public EmployeeResponse update(@AuthenticationPrincipal UserPrincipal principal,
                                   @PathVariable UUID shopId,
                                   @PathVariable UUID employeeId,
                                   @Valid @RequestBody EmployeeRequest request) {
        return employeeService.update(principal, shopId, employeeId, request);
    }

    @PostMapping("/{employeeId}/services")
    @Operation(summary = "Assign a service to an employee (or update availability)")
    public EmployeeResponse assignService(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID shopId,
                                          @PathVariable UUID employeeId,
                                          @Valid @RequestBody AssignServiceRequest request) {
        return employeeService.assignService(principal, shopId, employeeId, request);
    }

    @DeleteMapping("/{employeeId}/services/{serviceId}")
    @Operation(summary = "Remove a service assignment from an employee")
    public MessageResponse removeService(@AuthenticationPrincipal UserPrincipal principal,
                                         @PathVariable UUID shopId,
                                         @PathVariable UUID employeeId,
                                         @PathVariable UUID serviceId) {
        employeeService.removeService(principal, shopId, employeeId, serviceId);
        return new MessageResponse("Service removed from employee");
    }

    @PostMapping("/{employeeId}/regenerate-portal-link")
    @Operation(summary = "Regenerate an employee's private portal link and revoke existing staff sessions")
    public EmployeeResponse regeneratePortalLink(@AuthenticationPrincipal UserPrincipal principal,
                                                 @PathVariable UUID shopId,
                                                 @PathVariable UUID employeeId) {
        return employeeService.regeneratePortalLink(principal, shopId, employeeId);
    }
}
