package com.smartslot.admin.controller;

import com.smartslot.admin.dto.AdminAiBriefResponse;
import com.smartslot.admin.dto.AdminAskRequest;
import com.smartslot.admin.dto.AdminAskResponse;
import com.smartslot.admin.dto.AdminDashboardResponse;
import com.smartslot.admin.dto.AdminInsightsResponse;
import com.smartslot.admin.dto.AdminSettingsResponse;
import com.smartslot.admin.dto.AdminShopInspectionResponse;
import com.smartslot.admin.dto.AdminShopVerificationResponse;
import com.smartslot.admin.dto.BlockUserRequest;
import com.smartslot.admin.dto.RejectShopRequest;
import com.smartslot.admin.dto.ShopStatusRequest;
import com.smartslot.admin.dto.UpdateAdminSettingsRequest;
import com.smartslot.admin.service.AdminAiInsightsService;
import com.smartslot.admin.service.AdminAssistantService;
import com.smartslot.admin.service.AdminService;
import com.smartslot.admin.service.AdminSettingsService;
import com.smartslot.admin.service.AdminShopVerificationService;
import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.category.dto.CategoryRequest;
import com.smartslot.category.dto.CategoryResponse;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.complaint.dto.ComplaintResponse;
import com.smartslot.complaint.dto.UpdateComplaintRequest;
import com.smartslot.complaint.entity.ComplaintStatus;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.dto.ShopDetailResponse;
import com.smartslot.shop.entity.ApprovalStatus;
import com.smartslot.user.dto.UserResponse;
import com.smartslot.user.entity.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Platform administration: dashboard, shop approvals, users, appointments, complaints, categories")
public class AdminController {

    private final AdminService adminService;
    private final AdminAiInsightsService aiInsightsService;
    private final AdminAssistantService adminAssistantService;
    private final AdminSettingsService settingsService;
    private final AdminShopVerificationService verificationService;

    public AdminController(AdminService adminService,
                           AdminAiInsightsService aiInsightsService,
                           AdminAssistantService adminAssistantService,
                           AdminSettingsService settingsService,
                           AdminShopVerificationService verificationService) {
        this.adminService = adminService;
        this.aiInsightsService = aiInsightsService;
        this.adminAssistantService = adminAssistantService;
        this.settingsService = settingsService;
        this.verificationService = verificationService;
    }

    @GetMapping("/settings")
    @Operation(summary = "Get platform-wide admin settings")
    public AdminSettingsResponse getSettings() {
        return settingsService.getSettings();
    }

    @PutMapping("/settings")
    @Operation(summary = "Update platform-wide admin settings")
    public AdminSettingsResponse updateSettings(@AuthenticationPrincipal UserPrincipal principal,
                                                @Valid @RequestBody UpdateAdminSettingsRequest request) {
        return settingsService.updateSettings(principal, request);
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Platform KPI summary for admin dashboard")
    public AdminDashboardResponse dashboard() {
        return adminService.getDashboard();
    }

    @GetMapping("/dashboard/insights")
    @Operation(summary = "Real-time platform analytics filtered by date range (TODAY, WEEK, or MONTH)")
    public AdminInsightsResponse dashboardInsights(
            @RequestParam(defaultValue = "WEEK") String range) {
        return aiInsightsService.buildInsights(range);
    }

    @PostMapping("/dashboard/ai-brief")
    @Operation(summary = "Generate an AI-powered executive briefing grounded in live metrics for the selected range")
    public AdminAiBriefResponse generateAiBrief(
            @RequestParam(defaultValue = "WEEK") String range) {
        return aiInsightsService.generateAiBrief(range);
    }

    @PostMapping("/dashboard/ask")
    @Operation(summary = "Ask a natural-language question about live platform data (returns summary + chart)")
    public AdminAskResponse askDashboardAi(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "WEEK") String range,
            @Valid @RequestBody AdminAskRequest request) {
        return adminAssistantService.ask(principal == null ? null : principal.getId(), request.question(), range);
    }

    @PostMapping("/assistant/ask")
    @Operation(summary = "AI Admin Assistant: natural-language analytics with summaries, KPIs, and chart data")
    public AdminAskResponse askAssistant(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "WEEK") String range,
            @Valid @RequestBody AdminAskRequest request) {
        return adminAssistantService.ask(principal == null ? null : principal.getId(), request.question(), range);
    }

    // --- Shops ---

    @GetMapping("/shops")
    @Operation(summary = "List shops with optional approval status and search query filters")
    public PageResponse<ShopDetailResponse> listShops(
            @RequestParam(required = false) ApprovalStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.listShops(status, q,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/shops/{id}")
    @Operation(summary = "Get full shop verification details including owner, services, staff, working hours, and breaks")
    public AdminShopInspectionResponse getShopDetail(@AuthenticationPrincipal UserPrincipal principal,
                                                     @PathVariable UUID id) {
        return adminService.getShopInspection(principal, id);
    }

    @PostMapping("/shops/{id}/ai-verify")
    @Operation(summary = "Run AI Shop Verification Assistant (extracts info, flags missing fields & inconsistencies, summarizes for admin)")
    public AdminShopVerificationResponse verifyShopWithAi(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable UUID id) {
        return verificationService.verifyShop(principal, id);
    }

    @PutMapping("/shops/{id}/approve")
    @Operation(summary = "Approve a pending or rejected shop")
    public ShopDetailResponse approveShop(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID id) {
        return adminService.approveShop(principal, id);
    }

    @PutMapping("/shops/{id}/reject")
    @Operation(summary = "Reject a shop with a reason")
    public ShopDetailResponse rejectShop(@AuthenticationPrincipal UserPrincipal principal,
                                         @PathVariable UUID id,
                                         @Valid @RequestBody RejectShopRequest request) {
        return adminService.rejectShop(principal, id, request);
    }

    @PutMapping("/shops/{id}/status")
    @Operation(summary = "Enable or disable a shop")
    public ShopDetailResponse setShopStatus(@PathVariable UUID id,
                                            @Valid @RequestBody ShopStatusRequest request) {
        return adminService.setShopActive(id, request.active());
    }

    // --- Users ---

    @GetMapping("/users")
    @Operation(summary = "List platform users with optional role filter")
    public PageResponse<UserResponse> listUsers(
            @RequestParam(required = false) Role role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.listUsers(role,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @PutMapping("/users/{id}/block")
    @Operation(summary = "Block a user account and revoke active refresh tokens")
    public UserResponse blockUser(@AuthenticationPrincipal UserPrincipal principal,
                                  @PathVariable UUID id,
                                  @Valid @RequestBody(required = false) BlockUserRequest request) {
        return adminService.blockUser(principal, id, request);
    }

    @PutMapping("/users/{id}/unblock")
    @Operation(summary = "Unblock a user account")
    public UserResponse unblockUser(@PathVariable UUID id) {
        return adminService.unblockUser(id);
    }

    // --- Appointments ---

    @GetMapping("/appointments")
    @Operation(summary = "List all appointments across the platform")
    public PageResponse<AppointmentResponse> listAppointments(
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) AppointmentStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.listAppointments(shopId, employeeId, status, from, to,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    // --- Complaints ---

    @GetMapping("/complaints")
    @Operation(summary = "List complaints with optional status filter")
    public PageResponse<ComplaintResponse> listComplaints(
            @RequestParam(required = false) ComplaintStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.listComplaints(status,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @PutMapping("/complaints/{id}")
    @Operation(summary = "Update complaint status and admin notes")
    public ComplaintResponse updateComplaint(@AuthenticationPrincipal UserPrincipal principal,
                                             @PathVariable UUID id,
                                             @Valid @RequestBody UpdateComplaintRequest request) {
        return adminService.updateComplaint(principal, id, request);
    }

    // --- Categories CRUD ---

    @GetMapping("/categories")
    @Operation(summary = "List all categories (including inactive)")
    public List<CategoryResponse> listCategories() {
        return adminService.listAllCategories();
    }

    @PostMapping("/categories")
    @Operation(summary = "Create a new business category")
    public ResponseEntity<CategoryResponse> createCategory(@Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createCategory(request));
    }

    @PutMapping("/categories/{id}")
    @Operation(summary = "Update an existing category")
    public CategoryResponse updateCategory(@PathVariable UUID id,
                                           @Valid @RequestBody CategoryRequest request) {
        return adminService.updateCategory(id, request);
    }

    @PatchMapping("/categories/{id}/status")
    @Operation(summary = "Activate or deactivate a category")
    public CategoryResponse setCategoryStatus(@PathVariable UUID id, @RequestParam boolean active) {
        return adminService.setCategoryActive(id, active);
    }

    @DeleteMapping("/categories/{id}")
    @Operation(summary = "Deactivate a category")
    public CategoryResponse deleteCategory(@PathVariable UUID id) {
        return adminService.setCategoryActive(id, false);
    }
}
