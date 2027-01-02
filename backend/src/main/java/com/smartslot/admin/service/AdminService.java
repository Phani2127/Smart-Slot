package com.smartslot.admin.service;

import com.smartslot.admin.dto.AdminDashboardResponse;
import com.smartslot.admin.dto.AdminShopInspectionResponse;
import com.smartslot.admin.dto.BlockUserRequest;
import com.smartslot.admin.dto.RejectShopRequest;
import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.auth.repository.RefreshTokenRepository;
import com.smartslot.availability.service.AvailabilityConfigService;
import com.smartslot.category.dto.CategoryRequest;
import com.smartslot.category.dto.CategoryResponse;
import com.smartslot.category.service.CategoryService;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.complaint.dto.ComplaintResponse;
import com.smartslot.complaint.dto.UpdateComplaintRequest;
import com.smartslot.complaint.entity.ComplaintStatus;
import com.smartslot.complaint.repository.ComplaintRepository;
import com.smartslot.complaint.service.ComplaintService;
import com.smartslot.employee.service.EmployeeService;
import com.smartslot.exception.BadRequestException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.security.AuditLogService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.service.ShopServiceManager;
import com.smartslot.shop.dto.ShopDetailResponse;
import com.smartslot.shop.entity.ApprovalStatus;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.repository.ShopRepository;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.dto.UserResponse;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.mapper.UserMapper;
import com.smartslot.user.repository.UserRepository;
import com.smartslot.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final UserService userService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ShopRepository shopRepository;
    private final ShopService shopService;
    private final ShopServiceManager shopServiceManager;
    private final EmployeeService employeeService;
    private final AvailabilityConfigService availabilityConfigService;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentService appointmentService;
    private final ComplaintRepository complaintRepository;
    private final ComplaintService complaintService;
    private final CategoryService categoryService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public AdminService(UserRepository userRepository,
                        UserService userService,
                        RefreshTokenRepository refreshTokenRepository,
                        ShopRepository shopRepository,
                        ShopService shopService,
                        ShopServiceManager shopServiceManager,
                        EmployeeService employeeService,
                        AvailabilityConfigService availabilityConfigService,
                        AppointmentRepository appointmentRepository,
                        AppointmentService appointmentService,
                        ComplaintRepository complaintRepository,
                        ComplaintService complaintService,
                        CategoryService categoryService,
                        NotificationService notificationService,
                        AuditLogService auditLogService,
                        Clock clock) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.shopRepository = shopRepository;
        this.shopService = shopService;
        this.shopServiceManager = shopServiceManager;
        this.employeeService = employeeService;
        this.availabilityConfigService = availabilityConfigService;
        this.appointmentRepository = appointmentRepository;
        this.appointmentService = appointmentService;
        this.complaintRepository = complaintRepository;
        this.complaintService = complaintService;
        this.categoryService = categoryService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse getDashboard() {
        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        Instant dayStart = todayUtc.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant dayEnd = todayUtc.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        return new AdminDashboardResponse(
                userRepository.count(),
                userRepository.countByRole(Role.CUSTOMER),
                userRepository.countByRole(Role.SHOP_OWNER),
                shopRepository.count(),
                shopRepository.countByApprovalStatus(ApprovalStatus.PENDING),
                shopRepository.countByApprovalStatus(ApprovalStatus.APPROVED),
                shopRepository.countByApprovalStatus(ApprovalStatus.REJECTED),
                appointmentRepository.count(),
                appointmentRepository.countByStatus(AppointmentStatus.CONFIRMED),
                appointmentRepository.countByStatus(AppointmentStatus.COMPLETED),
                appointmentRepository.countByStatus(AppointmentStatus.CANCELLED),
                appointmentRepository.countByStartTimeGreaterThanEqualAndStartTimeLessThan(dayStart, dayEnd),
                complaintRepository.countByStatus(ComplaintStatus.OPEN)
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<ShopDetailResponse> listShops(ApprovalStatus status, Pageable pageable) {
        return listShops(status, null, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShopDetailResponse> listShops(ApprovalStatus status, String query, Pageable pageable) {
        String cleanQuery = (query == null || query.isBlank()) ? null : query.trim();
        Page<Shop> page;
        if (cleanQuery == null) {
            page = status == null
                    ? shopRepository.findAll(pageable)
                    : shopRepository.findByApprovalStatus(status, pageable);
        } else {
            String pattern = "%" + cleanQuery.toLowerCase(Locale.ROOT) + "%";
            page = status == null
                    ? shopRepository.searchForAdminAllStatuses(pattern, pageable)
                    : shopRepository.searchForAdminByStatus(status, pattern, pageable);
        }
        return PageResponse.from(page.map(shopService::toDetailResponse));
    }

    @Transactional(readOnly = true)
    public AdminShopInspectionResponse getShopInspection(UserPrincipal adminPrincipal, UUID shopId) {
        Shop shop = shopService.findByIdOrThrow(shopId);
        return new AdminShopInspectionResponse(
                shopService.toDetailResponse(shop),
                UserMapper.toResponse(shop.getOwner()),
                shopServiceManager.listOwnerByShop(adminPrincipal, shopId),
                employeeService.listOwnerByShop(adminPrincipal, shopId),
                availabilityConfigService.getShopWorkingHours(adminPrincipal, shopId),
                availabilityConfigService.getShopBreaks(adminPrincipal, shopId)
        );
    }

    @Transactional
    public ShopDetailResponse approveShop(UserPrincipal adminPrincipal, UUID shopId) {
        Shop shop = shopService.findByIdOrThrow(shopId);
        User admin = userService.findByIdOrThrow(adminPrincipal.getId());
        shop.setApprovalStatus(ApprovalStatus.APPROVED);
        shop.setRejectionReason(null);
        shop.setApprovedBy(admin);
        shop.setApprovedAt(Instant.now(clock));
        shop = shopRepository.save(shop);

        notificationService.notifyUser(
                shop.getOwner(),
                NotificationType.SHOP_APPROVED,
                "Shop Approved",
                "Your shop \"" + shop.getName() + "\" has been approved and is now live for bookings.",
                "SHOP",
                shop.getId()
        );
        auditLogService.record(adminPrincipal, "SHOP_APPROVED", "SHOP", shop.getId(),
                "Approved shop: " + shop.getName());
        return shopService.toDetailResponse(shop);
    }

    @Transactional
    public ShopDetailResponse rejectShop(UserPrincipal adminPrincipal, UUID shopId, RejectShopRequest req) {
        Shop shop = shopService.findByIdOrThrow(shopId);
        User admin = userService.findByIdOrThrow(adminPrincipal.getId());
        shop.setApprovalStatus(ApprovalStatus.REJECTED);
        shop.setRejectionReason(req.reason().trim());
        shop.setApprovedBy(admin);
        shop.setApprovedAt(null);
        shop = shopRepository.save(shop);

        notificationService.notifyUser(
                shop.getOwner(),
                NotificationType.SHOP_REJECTED,
                "Shop Rejected",
                "Your shop \"" + shop.getName() + "\" was rejected. Reason: " + req.reason().trim(),
                "SHOP",
                shop.getId()
        );
        auditLogService.record(adminPrincipal, "SHOP_REJECTED", "SHOP", shop.getId(),
                "Rejected shop: " + shop.getName() + " — " + req.reason().trim());
        return shopService.toDetailResponse(shop);
    }

    @Transactional
    public ShopDetailResponse setShopActive(UUID shopId, boolean active) {
        Shop shop = shopService.findByIdOrThrow(shopId);
        shop.setActive(active);
        return shopService.toDetailResponse(shopRepository.save(shop));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> listUsers(Role role, Pageable pageable) {
        Page<User> page = role == null
                ? userRepository.findAll(pageable)
                : userRepository.findByRole(role, pageable);
        return PageResponse.from(page.map(UserMapper::toResponse));
    }

    @Transactional
    public UserResponse blockUser(UserPrincipal adminPrincipal, UUID userId, BlockUserRequest req) {
        if (adminPrincipal.getId().equals(userId)) {
            throw new BadRequestException("Admins cannot block themselves");
        }
        User user = userService.findByIdOrThrow(userId);
        if (user.getRole() == Role.ADMIN) {
            throw new BadRequestException("Cannot block another admin account");
        }
        user.setBlocked(true);
        user.setBlockedReason(req != null && req.reason() != null && !req.reason().isBlank()
                ? req.reason().trim() : "Blocked by administrator");
        user = userRepository.save(user);
        refreshTokenRepository.revokeAllActiveByUserId(userId, Instant.now(clock));
        auditLogService.record(adminPrincipal, "USER_BLOCKED", "USER", userId,
                "Blocked user " + user.getEmail() + " — " + user.getBlockedReason());
        return UserMapper.toResponse(user);
    }

    @Transactional
    public UserResponse unblockUser(UUID userId) {
        User user = userService.findByIdOrThrow(userId);
        user.setBlocked(false);
        user.setBlockedReason(null);
        return UserMapper.toResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> listAppointments(UUID shopId, UUID employeeId, AppointmentStatus status,
                                                              Instant from, Instant to, Pageable pageable) {
        return appointmentService.listAdminAppointments(shopId, employeeId, status, from, to, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<ComplaintResponse> listComplaints(ComplaintStatus status, Pageable pageable) {
        return complaintService.listForAdmin(status, pageable);
    }

    @Transactional
    public ComplaintResponse updateComplaint(UserPrincipal adminPrincipal, UUID complaintId, UpdateComplaintRequest req) {
        return complaintService.updateForAdmin(adminPrincipal, complaintId, req);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAllCategories() {
        return categoryService.listAll();
    }

    @Transactional
    public CategoryResponse createCategory(CategoryRequest req) {
        return categoryService.create(req);
    }

    @Transactional
    public CategoryResponse updateCategory(UUID id, CategoryRequest req) {
        return categoryService.update(id, req);
    }

    @Transactional
    public CategoryResponse setCategoryActive(UUID id, boolean active) {
        return categoryService.setActive(id, active);
    }
}
