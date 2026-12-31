package com.smartslot.appointment.service;

import com.smartslot.appointment.dto.AppointmentHistoryResponse;
import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.dto.AppointmentServiceItemDto;
import com.smartslot.appointment.dto.BookAppointmentRequest;
import com.smartslot.appointment.dto.CancelRequest;
import com.smartslot.appointment.dto.RescheduleRequest;
import com.smartslot.appointment.dto.UpdateAppointmentStatusRequest;
import com.smartslot.appointment.dto.WalkInAppointmentRequest;
import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentServiceItem;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.entity.AppointmentStatusHistory;
import com.smartslot.appointment.entity.BookingSource;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.repository.AppointmentServiceItemRepository;
import com.smartslot.appointment.repository.AppointmentStatusHistoryRepository;
import com.smartslot.availability.service.AvailabilityConfigService;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.employee.entity.Employee;
import com.smartslot.employee.repository.EmployeeRepository;
import com.smartslot.employee.repository.EmployeeServiceMappingRepository;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.security.OwnershipValidator;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.service.service.ShopServiceManager;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AppointmentService {

    public static final int MAX_RESCHEDULES = 2;
    private static final String REF_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AppointmentRepository appointmentRepository;
    private final AppointmentServiceItemRepository serviceItemRepository;
    private final AppointmentStatusHistoryRepository historyRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeServiceMappingRepository mappingRepository;
    private final ShopService shopService;
    private final ShopServiceManager shopServiceManager;
    private final UserService userService;
    private final AvailabilityConfigService availabilityConfigService;
    private final NotificationService notificationService;
    private final OwnershipValidator ownershipValidator;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              AppointmentServiceItemRepository serviceItemRepository,
                              AppointmentStatusHistoryRepository historyRepository,
                              EmployeeRepository employeeRepository,
                              EmployeeServiceMappingRepository mappingRepository,
                              ShopService shopService,
                              ShopServiceManager shopServiceManager,
                              UserService userService,
                              AvailabilityConfigService availabilityConfigService,
                              NotificationService notificationService,
                              OwnershipValidator ownershipValidator,
                              Clock clock) {
        this.appointmentRepository = appointmentRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.historyRepository = historyRepository;
        this.employeeRepository = employeeRepository;
        this.mappingRepository = mappingRepository;
        this.shopService = shopService;
        this.shopServiceManager = shopServiceManager;
        this.userService = userService;
        this.availabilityConfigService = availabilityConfigService;
        this.notificationService = notificationService;
        this.ownershipValidator = ownershipValidator;
        this.clock = clock;
    }

    @Transactional
    public AppointmentResponse bookOnline(UserPrincipal customerPrincipal, BookAppointmentRequest req) {
        User customer = userService.findByIdOrThrow(customerPrincipal.getId());
        Shop shop = shopService.requirePublicShop(req.shopId());
        List<UUID> serviceIds = req.resolvedServiceIds();
        if (serviceIds.isEmpty()) {
            throw new BadRequestException("At least one service must be selected");
        }

        List<ShopServiceEntity> selectedServices = new ArrayList<>(serviceIds.size());
        int totalDuration = 0;
        BigDecimal totalPrice = BigDecimal.ZERO;
        for (UUID sid : serviceIds) {
            ShopServiceEntity svc = shopServiceManager.findByIdAndShopOrThrow(sid, shop.getId());
            if (!svc.isActive()) {
                throw new BadRequestException("Selected service is not currently active: " + svc.getName());
            }
            selectedServices.add(svc);
            totalDuration += svc.getDurationMinutes();
            totalPrice = totalPrice.add(svc.getPrice());
        }

        Instant now = Instant.now(clock);
        validateAdvanceWindow(shop, req.startTime(), now);
        Instant endTime = req.startTime().plus(Duration.ofMinutes(totalDuration));

        Employee assigned = selectAndLockAvailableEmployee(shop, serviceIds, req.employeeId(), req.startTime(), endTime, null);

        ShopServiceEntity primaryService = selectedServices.get(0);
        Appointment appt = new Appointment(
                generateUniqueBookingRef(),
                shop,
                primaryService,
                assigned,
                customer,
                BookingSource.ONLINE,
                req.startTime(),
                endTime,
                totalDuration,
                totalPrice
        );
        appt.setCustomerNotes(blankToNull(req.customerNotes()));
        appt = appointmentRepository.save(appt);

        List<AppointmentServiceItem> items = saveServiceItems(appt, selectedServices);

        recordHistory(appt, null, AppointmentStatus.CONFIRMED, null, appt.getStartTime(), customer, "Online booking created");
        notifyBookingConfirmed(appt, items);
        return toResponse(appt, items);
    }

    @Transactional
    public AppointmentResponse createWalkIn(UserPrincipal ownerPrincipal, WalkInAppointmentRequest req) {
        Shop shop = shopService.requireOwnedShop(ownerPrincipal, req.shopId());
        User actor = userService.findByIdOrThrow(ownerPrincipal.getId());
        ShopServiceEntity service = shopServiceManager.findByIdAndShopOrThrow(req.serviceId(), shop.getId());
        if (!service.isActive()) {
            throw new BadRequestException("Selected service is not currently active");
        }

        User customer = req.customerId() == null ? null : userService.findByIdOrThrow(req.customerId());
        String guestName = blankToNull(req.guestName());
        if (customer == null && guestName == null) {
            throw new BadRequestException("Either customerId or guestName is required for walk-in appointments");
        }

        Instant now = Instant.now(clock);
        if (req.startTime().isBefore(now.minus(Duration.ofMinutes(5)))) {
            throw new BadRequestException("Walk-in start time cannot be in the past");
        }
        Instant endTime = req.startTime().plus(Duration.ofMinutes(service.getDurationMinutes()));

        Employee assigned = selectAndLockAvailableEmployee(shop, List.of(service.getId()), req.employeeId(), req.startTime(), endTime, null);

        Appointment appt = new Appointment(
                generateUniqueBookingRef(),
                shop,
                service,
                assigned,
                customer,
                BookingSource.WALK_IN,
                req.startTime(),
                endTime,
                service.getDurationMinutes(),
                service.getPrice()
        );
        appt.setGuestName(guestName);
        appt.setGuestPhone(blankToNull(req.guestPhone()));
        appt.setGuestEmail(blankToNull(req.guestEmail()));
        appt.setCustomerNotes(blankToNull(req.customerNotes()));
        appt = appointmentRepository.save(appt);

        List<AppointmentServiceItem> items = saveServiceItems(appt, List.of(service));

        recordHistory(appt, null, AppointmentStatus.CONFIRMED, null, appt.getStartTime(), actor, "Walk-in booking created");
        notifyBookingConfirmed(appt, items);
        return toResponse(appt, items);
    }

    @Transactional
    public AppointmentResponse cancelByCustomer(UserPrincipal customerPrincipal, UUID appointmentId, CancelRequest req) {
        Appointment appt = findByIdOrThrow(appointmentId);
        if (appt.getCustomer() == null || !appt.getCustomer().getId().equals(customerPrincipal.getId())) {
            throw new ForbiddenException("You do not have permission to cancel this appointment");
        }
        if (appt.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed appointments can be cancelled");
        }

        Instant now = Instant.now(clock);
        enforceCutoff(appt, now, "cancel");

        User actor = userService.findByIdOrThrow(customerPrincipal.getId());
        String reason = req != null ? blankToNull(req.reason()) : null;
        return performCancel(appt, actor, reason, true);
    }

    @Transactional
    public AppointmentResponse cancelByOwnerOrAdmin(UserPrincipal actorPrincipal, UUID appointmentId, CancelRequest req) {
        Appointment appt = findByIdOrThrow(appointmentId);
        ownershipValidator.requireOwnerOrAdmin(actorPrincipal, appt.getShop().getOwner().getId(), "appointment");
        if (appt.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed appointments can be cancelled");
        }

        User actor = userService.findByIdOrThrow(actorPrincipal.getId());
        String reason = req != null ? blankToNull(req.reason()) : null;
        return performCancel(appt, actor, reason, false);
    }

    @Transactional
    public AppointmentResponse rescheduleByCustomer(UserPrincipal customerPrincipal, UUID appointmentId, RescheduleRequest req) {
        Appointment appt = findByIdOrThrow(appointmentId);
        if (appt.getCustomer() == null || !appt.getCustomer().getId().equals(customerPrincipal.getId())) {
            throw new ForbiddenException("You do not have permission to reschedule this appointment");
        }
        return performReschedule(appt, customerPrincipal.getId(), req, true);
    }

    @Transactional
    public AppointmentResponse rescheduleByOwner(UserPrincipal ownerPrincipal, UUID appointmentId, RescheduleRequest req) {
        Appointment appt = findByIdOrThrow(appointmentId);
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, appt.getShop().getOwner().getId(), "appointment");
        return performReschedule(appt, ownerPrincipal.getId(), req, false);
    }

    @Transactional
    public AppointmentResponse updateStatusByOwnerOrAdmin(UserPrincipal actorPrincipal, UUID appointmentId,
                                                          UpdateAppointmentStatusRequest req) {
        Appointment appt = findByIdOrThrow(appointmentId);
        ownershipValidator.requireOwnerOrAdmin(actorPrincipal, appt.getShop().getOwner().getId(), "appointment");

        if (appt.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Cannot transition appointment from terminal status " + appt.getStatus());
        }

        AppointmentStatus target = req.status();
        if (target == AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Appointment is already CONFIRMED");
        }

        Instant now = Instant.now(clock);
        // Allow COMPLETED before start time (e.g. customer served early); keep NO_SHOW blocked until start time
        if (target == AppointmentStatus.NO_SHOW && now.isBefore(appt.getStartTime())) {
            throw new BadRequestException("Cannot mark appointment as " + target + " before its start time");
        }

        User actor = userService.findByIdOrThrow(actorPrincipal.getId());
        String note = blankToNull(req.note());

        if (target == AppointmentStatus.CANCELLED) {
            return performCancel(appt, actor, note, false);
        }

        AppointmentStatus oldStatus = appt.getStatus();
        appt.setStatus(target);
        appt = appointmentRepository.save(appt);

        recordHistory(appt, oldStatus, target, appt.getStartTime(), appt.getStartTime(), actor,
                note != null ? note : "Marked as " + target);

        if (appt.getCustomer() != null) {
            NotificationType type = target == AppointmentStatus.COMPLETED
                    ? NotificationType.BOOKING_COMPLETED : NotificationType.BOOKING_NO_SHOW;
            String title = target == AppointmentStatus.COMPLETED ? "Appointment Completed" : "Marked as No-Show";
            String msg = "Your appointment " + appt.getBookingReference() + " at " + appt.getShop().getName()
                    + " has been marked as " + target + ".";
            notificationService.notifyUser(appt.getCustomer(), type, title, msg, "APPOINTMENT", appt.getId());
        }

        return toResponse(appt);
    }

    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> listCustomerAppointments(UUID customerId, AppointmentStatus status, Pageable pageable) {
        Specification<Appointment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("customer").get("id"), customerId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Appointment> page = appointmentRepository.findAll(spec, withDefaultSort(pageable));
        return toResponsePage(page);
    }

    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> listOwnerAppointments(UUID ownerId, UUID shopId, UUID employeeId,
                                                                   UUID serviceId, AppointmentStatus status,
                                                                   Instant fromTime, Instant toTime, Pageable pageable) {
        Specification<Appointment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("shop").get("owner").get("id"), ownerId));
            if (shopId != null) {
                predicates.add(cb.equal(root.get("shop").get("id"), shopId));
            }
            if (employeeId != null) {
                predicates.add(cb.equal(root.get("employee").get("id"), employeeId));
            }
            if (serviceId != null) {
                predicates.add(cb.equal(root.get("service").get("id"), serviceId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startTime"), fromTime));
            }
            if (toTime != null) {
                predicates.add(cb.lessThan(root.get("startTime"), toTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Appointment> page = appointmentRepository.findAll(spec, withDefaultSort(pageable));
        return toResponsePage(page);
    }

    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> listAdminAppointments(UUID shopId, UUID employeeId, AppointmentStatus status,
                                                                   Instant fromTime, Instant toTime, Pageable pageable) {
        Specification<Appointment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (shopId != null) {
                predicates.add(cb.equal(root.get("shop").get("id"), shopId));
            }
            if (employeeId != null) {
                predicates.add(cb.equal(root.get("employee").get("id"), employeeId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startTime"), fromTime));
            }
            if (toTime != null) {
                predicates.add(cb.lessThan(root.get("startTime"), toTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Appointment> page = appointmentRepository.findAll(spec, withDefaultSort(pageable));
        return toResponsePage(page);
    }

    private Pageable withDefaultSort(Pageable pageable) {
        if (pageable.getSort().isSorted()) {
            return pageable;
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "startTime"));
    }

    @Transactional(readOnly = true)
    public List<AppointmentHistoryResponse> getHistoryForOwnerOrAdmin(UserPrincipal actorPrincipal, UUID appointmentId) {
        Appointment appt = findByIdOrThrow(appointmentId);
        ownershipValidator.requireOwnerOrAdmin(actorPrincipal, appt.getShop().getOwner().getId(), "appointment");
        return historyRepository.findByAppointmentIdOrderByCreatedAtAsc(appointmentId).stream()
                .map(h -> new AppointmentHistoryResponse(
                        h.getId(), appt.getId(), h.getOldStatus(), h.getNewStatus(),
                        h.getOldStartTime(), h.getNewStartTime(),
                        h.getChangedBy().getId(), h.getChangedBy().getFullName(),
                        h.getNote(), h.getCreatedAt()
                )).toList();
    }

    @Transactional(readOnly = true)
    public Appointment findByIdOrThrow(UUID id) {
        return appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
    }

    private AppointmentResponse performCancel(Appointment appt, User actor, String reason, boolean byCustomer) {
        AppointmentStatus oldStatus = appt.getStatus();
        appt.setStatus(AppointmentStatus.CANCELLED);
        appt.setCancellationReason(reason);
        appt.setCancelledBy(actor);
        appt = appointmentRepository.save(appt);

        recordHistory(appt, oldStatus, AppointmentStatus.CANCELLED, appt.getStartTime(), appt.getStartTime(), actor,
                reason != null ? reason : "Appointment cancelled");

        String msg = "Appointment " + appt.getBookingReference() + " at " + appt.getShop().getName()
                + " for " + formatInShopZone(appt.getStartTime(), appt.getShop()) + " has been cancelled.";
        if (appt.getCustomer() != null) {
            notificationService.notifyUser(appt.getCustomer(), NotificationType.BOOKING_CANCELLED,
                    "Booking Cancelled", msg, "APPOINTMENT", appt.getId());
        }
        if (byCustomer) {
            notificationService.notifyUser(appt.getShop().getOwner(), NotificationType.BOOKING_CANCELLED,
                    "Customer Cancelled Booking", msg, "APPOINTMENT", appt.getId());
        }
        return toResponse(appt);
    }

    private AppointmentResponse performReschedule(Appointment appt, UUID actorUserId, RescheduleRequest req,
                                                  boolean enforceCustomerRules) {
        if (appt.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed appointments can be rescheduled");
        }
        if (appt.getRescheduleCount() >= MAX_RESCHEDULES) {
            throw new BadRequestException("Maximum reschedule limit (" + MAX_RESCHEDULES + ") reached for this appointment");
        }

        Instant now = Instant.now(clock);
        Shop shop = appt.getShop();
        if (enforceCustomerRules) {
            enforceCutoff(appt, now, "reschedule");
            validateAdvanceWindow(shop, req.newStartTime(), now);
        } else if (req.newStartTime().isBefore(now.minus(Duration.ofMinutes(5)))) {
            throw new BadRequestException("New start time cannot be in the past");
        }

        Instant oldStart = appt.getStartTime();
        Instant newStart = req.newStartTime();
        Instant newEnd = newStart.plus(Duration.ofMinutes(appt.getDurationMinutesSnapshot()));
        UUID requestedEmpId = req.employeeId() != null ? req.employeeId() : appt.getEmployee().getId();

        // Deterministically lock old & new employee if switching to prevent deadlocks
        if (!requestedEmpId.equals(appt.getEmployee().getId())) {
            List<UUID> lockOrder = new ArrayList<>(List.of(appt.getEmployee().getId(), requestedEmpId));
            lockOrder.sort(Comparator.naturalOrder());
            for (UUID empId : lockOrder) {
                employeeRepository.findByIdAndShopIdForUpdate(empId, shop.getId());
            }
        }

        List<UUID> bookedServiceIds = loadServiceItems(appt).stream()
                .map(i -> i.getService().getId())
                .toList();
        if (bookedServiceIds.isEmpty()) {
            bookedServiceIds = List.of(appt.getService().getId());
        }
        Employee newEmp = selectAndLockAvailableEmployee(shop, bookedServiceIds, requestedEmpId, newStart, newEnd, appt.getId());

        appt.setEmployee(newEmp);
        appt.setStartTime(newStart);
        appt.setEndTime(newEnd);
        appt.setRescheduleCount(appt.getRescheduleCount() + 1);
        appt = appointmentRepository.save(appt);

        User actor = userService.findByIdOrThrow(actorUserId);
        String note = blankToNull(req.note());
        recordHistory(appt, AppointmentStatus.CONFIRMED, AppointmentStatus.CONFIRMED, oldStart, newStart, actor,
                note != null ? note : "Appointment rescheduled");

        String msg = "Appointment " + appt.getBookingReference() + " at " + shop.getName()
                + " moved from " + formatInShopZone(oldStart, shop)
                + " to " + formatInShopZone(newStart, shop) + ".";
        if (appt.getCustomer() != null) {
            notificationService.notifyUser(appt.getCustomer(), NotificationType.BOOKING_RESCHEDULED,
                    "Booking Rescheduled", msg, "APPOINTMENT", appt.getId());
        }
        if (enforceCustomerRules) {
            notificationService.notifyUser(shop.getOwner(), NotificationType.BOOKING_RESCHEDULED,
                    "Booking Rescheduled", msg, "APPOINTMENT", appt.getId());
        }
        return toResponse(appt);
    }

    private Employee selectAndLockAvailableEmployee(Shop shop, List<UUID> serviceIds, UUID specificEmployeeId,
                                                    Instant startTime, Instant endTime, UUID excludeAppointmentId) {
        if (specificEmployeeId != null) {
            Employee emp = employeeRepository.findByIdAndShopIdForUpdate(specificEmployeeId, shop.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found in this shop"));
            if (!emp.isActive()) {
                throw new BadRequestException("Selected employee is not active");
            }
            for (UUID serviceId : serviceIds) {
                boolean eligible = mappingRepository.existsByEmployeeIdAndServiceIdAndShopIdAndAvailableTrue(
                        specificEmployeeId, serviceId, shop.getId());
                if (!eligible) {
                    throw new BadRequestException("Selected employee does not perform all selected services");
                }
            }
            if (!availabilityConfigService.isEmployeeScheduleOpenForSlot(shop, emp, startTime, endTime, excludeAppointmentId)) {
                throw new ConflictException("Selected time slot is no longer available");
            }
            return emp;
        }

        // "Any available employee": fetch eligible for ALL selected services, lock deterministically by ascending UUID
        List<Employee> eligible = serviceIds.size() == 1
                ? employeeRepository.findEligibleForService(shop.getId(), serviceIds.get(0))
                : employeeRepository.findEligibleForAllServices(shop.getId(), serviceIds, serviceIds.size());
        if (eligible.isEmpty()) {
            throw new BadRequestException("No single employee is available to perform all selected services");
        }

        ZoneId zoneId = ZoneId.of(shop.getTimezone());
        LocalDate targetDate = startTime.atZone(zoneId).toLocalDate();
        Instant dayStart = targetDate.atStartOfDay(zoneId).toInstant();
        Instant dayEnd = targetDate.plusDays(1).atStartOfDay(zoneId).toInstant();

        List<UUID> sortedIds = eligible.stream()
                .map(Employee::getId)
                .sorted(Comparator.naturalOrder())
                .toList();

        Map<UUID, Employee> lockedById = new HashMap<>();
        for (UUID empId : sortedIds) {
            employeeRepository.findByIdAndShopIdForUpdate(empId, shop.getId())
                    .ifPresent(emp -> lockedById.put(empId, emp));
        }

        Map<UUID, Long> countsByEmp = new HashMap<>();
        for (Object[] row : appointmentRepository.countConfirmedByEmployeeInWindow(sortedIds, dayStart, dayEnd)) {
            countsByEmp.put((UUID) row[0], (Long) row[1]);
        }

        List<Employee> prioritized = lockedById.values().stream()
                .filter(Employee::isActive)
                .sorted(Comparator
                        .<Employee>comparingLong(e -> countsByEmp.getOrDefault(e.getId(), 0L))
                        .thenComparing(Employee::getId))
                .toList();

        for (Employee candidate : prioritized) {
            if (availabilityConfigService.isEmployeeScheduleOpenForSlot(shop, candidate, startTime, endTime, excludeAppointmentId)) {
                return candidate;
            }
        }
        throw new ConflictException("No employee is available for the selected time slot");
    }

    private void validateAdvanceWindow(Shop shop, Instant startTime, Instant now) {
        Instant minAllowed = now.plus(Duration.ofMinutes(shop.getMinBookingLeadMinutes()));
        if (startTime.isBefore(minAllowed)) {
            throw new BadRequestException(
                    "Appointments must be booked at least " + shop.getMinBookingLeadMinutes() + " minutes in advance");
        }
        ZoneId zoneId = ZoneId.of(shop.getTimezone());
        LocalDate today = now.atZone(zoneId).toLocalDate();
        LocalDate bookingDate = startTime.atZone(zoneId).toLocalDate();
        if (bookingDate.isAfter(today.plusDays(shop.getMaxAdvanceBookingDays()))) {
            throw new BadRequestException(
                    "Appointments cannot be booked more than " + shop.getMaxAdvanceBookingDays() + " days in advance");
        }
    }

    private void enforceCutoff(Appointment appt, Instant now, String action) {
        int cutoffMinutes = appt.getShop().getCancellationCutoffMinutes();
        Instant deadline = appt.getStartTime().minus(Duration.ofMinutes(cutoffMinutes));
        if (now.isAfter(deadline)) {
            throw new BadRequestException(
                    "Cannot " + action + " appointment within " + cutoffMinutes + " minutes of its start time");
        }
    }

    private void recordHistory(Appointment appt, AppointmentStatus oldStatus, AppointmentStatus newStatus,
                               Instant oldStart, Instant newStart, User actor, String note) {
        historyRepository.save(new AppointmentStatusHistory(appt, oldStatus, newStatus, oldStart, newStart, actor, note));
    }

    private void notifyBookingConfirmed(Appointment appt, List<AppointmentServiceItem> items) {
        String when = formatInShopZone(appt.getStartTime(), appt.getShop());
        String serviceLabel = formatServiceLabel(appt, items);
        if (appt.getCustomer() != null) {
            notificationService.notifyUser(appt.getCustomer(), NotificationType.BOOKING_CONFIRMED,
                    "Booking Confirmed",
                    "Your appointment " + appt.getBookingReference() + " for " + serviceLabel
                            + " at " + appt.getShop().getName() + " is confirmed for " + when + ".",
                    "APPOINTMENT", appt.getId());
        }
        notificationService.notifyUser(appt.getShop().getOwner(), NotificationType.BOOKING_CONFIRMED,
                "New Booking Received",
                "Appointment " + appt.getBookingReference() + " (" + appt.getBookingSource() + ") for "
                        + serviceLabel + " with " + appt.getEmployee().getFullName()
                        + " on " + when + ".",
                "APPOINTMENT", appt.getId());
    }

    private List<AppointmentServiceItem> saveServiceItems(Appointment appt, List<ShopServiceEntity> services) {
        List<AppointmentServiceItem> toSave = new ArrayList<>(services.size());
        for (int i = 0; i < services.size(); i++) {
            ShopServiceEntity svc = services.get(i);
            toSave.add(new AppointmentServiceItem(
                    appt, svc, svc.getName(), svc.getDurationMinutes(), svc.getPrice(), i
            ));
        }
        return serviceItemRepository.saveAll(toSave);
    }

    private List<AppointmentServiceItem> loadServiceItems(Appointment appt) {
        if (appt.getId() == null) {
            return List.of();
        }
        List<AppointmentServiceItem> items = serviceItemRepository.findByAppointmentIdOrderBySortOrderAsc(appt.getId());
        return items == null ? List.of() : items;
    }

    private PageResponse<AppointmentResponse> toResponsePage(Page<Appointment> page) {
        List<Appointment> content = page.getContent();
        Map<UUID, List<AppointmentServiceItem>> byAppt = new HashMap<>();
        if (!content.isEmpty()) {
            List<UUID> ids = content.stream().map(Appointment::getId).toList();
            List<AppointmentServiceItem> allItems = serviceItemRepository.findByAppointmentIdIn(ids);
            if (allItems != null) {
                for (AppointmentServiceItem item : allItems) {
                    byAppt.computeIfAbsent(item.getAppointment().getId(), k -> new ArrayList<>()).add(item);
                }
            }
        }
        Page<AppointmentResponse> mapped = page.map(a -> toResponse(a, byAppt.getOrDefault(a.getId(), List.of())));
        return PageResponse.from(mapped);
    }

    private String formatServiceLabel(Appointment appt, List<AppointmentServiceItem> items) {
        if (items == null || items.isEmpty()) {
            return appt.getService().getName();
        }
        return items.stream()
                .map(AppointmentServiceItem::getServiceNameSnapshot)
                .collect(java.util.stream.Collectors.joining(" + "));
    }

    private String formatInShopZone(Instant instant, Shop shop) {
        return instant.atZone(ZoneId.of(shop.getTimezone())).format(DISPLAY_FMT);
    }

    private String generateUniqueBookingRef() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("SS-");
            for (int i = 0; i < 8; i++) {
                sb.append(REF_CHARS.charAt(RANDOM.nextInt(REF_CHARS.length())));
            }
            String ref = sb.toString();
            if (!appointmentRepository.existsByBookingReference(ref)) {
                return ref;
            }
        }
        return "SS-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }

    public AppointmentResponse toResponse(Appointment a) {
        return toResponse(a, loadServiceItems(a));
    }

    public AppointmentResponse toResponse(Appointment a, List<AppointmentServiceItem> items) {
        List<AppointmentServiceItemDto> serviceDtos = (items == null || items.isEmpty())
                ? List.of(new AppointmentServiceItemDto(
                        a.getService().getId(),
                        a.getService().getName(),
                        a.getDurationMinutesSnapshot(),
                        a.getPriceSnapshot()))
                : items.stream()
                        .map(i -> new AppointmentServiceItemDto(
                                i.getService().getId(),
                                i.getServiceNameSnapshot(),
                                i.getDurationMinutesSnapshot(),
                                i.getPriceSnapshot()))
                        .toList();

        return new AppointmentResponse(
                a.getId(),
                a.getBookingReference(),
                a.getShop().getId(),
                a.getShop().getName(),
                a.getShop().getTimezone(),
                a.getService().getId(),
                formatServiceLabel(a, items),
                serviceDtos,
                a.getEmployee().getId(),
                a.getEmployee().getFullName(),
                a.getCustomer() != null ? a.getCustomer().getId() : null,
                a.getCustomer() != null ? a.getCustomer().getFullName() : null,
                a.getBookingSource(),
                a.getGuestName(),
                a.getGuestPhone(),
                a.getGuestEmail(),
                a.getStartTime(),
                a.getEndTime(),
                a.getDurationMinutesSnapshot(),
                a.getPriceSnapshot(),
                a.getStatus(),
                a.getCustomerNotes(),
                a.getCancellationReason(),
                a.getRescheduleCount(),
                a.getCheckedInAt(),
                a.getCreatedAt(),
                a.getUpdatedAt()
        );
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
