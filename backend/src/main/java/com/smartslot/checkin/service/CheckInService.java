package com.smartslot.checkin.service;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentServiceItem;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.entity.AppointmentStatusHistory;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.repository.AppointmentServiceItemRepository;
import com.smartslot.appointment.repository.AppointmentStatusHistoryRepository;
import com.smartslot.checkin.dto.CheckInAppointmentResponse;
import com.smartslot.checkin.dto.CheckInShopInfoResponse;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.entity.ShopImage;
import com.smartslot.shop.repository.ShopImageRepository;
import com.smartslot.shop.repository.ShopRepository;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CheckInService {

    private static final Duration LATE_GRACE = Duration.ofHours(2);
    private static final Duration EARLY_BUFFER = Duration.ofHours(2);

    private final ShopRepository shopRepository;
    private final ShopImageRepository shopImageRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentServiceItemRepository serviceItemRepository;
    private final AppointmentStatusHistoryRepository historyRepository;
    private final UserService userService;
    private final NotificationService notificationService;
    private final Clock clock;

    public CheckInService(ShopRepository shopRepository,
                          ShopImageRepository shopImageRepository,
                          AppointmentRepository appointmentRepository,
                          AppointmentServiceItemRepository serviceItemRepository,
                          AppointmentStatusHistoryRepository historyRepository,
                          UserService userService,
                          NotificationService notificationService,
                          Clock clock) {
        this.shopRepository = shopRepository;
        this.shopImageRepository = shopImageRepository;
        this.appointmentRepository = appointmentRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.historyRepository = historyRepository;
        this.userService = userService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CheckInShopInfoResponse getShopByToken(String token) {
        Shop shop = requireDiscoverableShopByToken(token);
        String primaryImageUrl = shopImageRepository
                .findByShopIdOrderByPrimaryDescSortOrderAscCreatedAtAsc(shop.getId())
                .stream()
                .findFirst()
                .map(ShopImage::getImageUrl)
                .orElse(null);

        return new CheckInShopInfoResponse(
                shop.getId(),
                shop.getName(),
                shop.getCategory() == null ? null : shop.getCategory().getName(),
                shop.getAddressLine(),
                shop.getArea(),
                shop.getCity(),
                shop.getTimezone(),
                primaryImageUrl
        );
    }

    @Transactional(readOnly = true)
    public List<CheckInAppointmentResponse> listEligibleAppointments(String token, UUID customerId) {
        Shop shop = requireDiscoverableShopByToken(token);
        Instant now = clock.instant();
        Instant[] window = computeEligibilityWindow(shop, now);

        return appointmentRepository.findEligibleForCheckIn(shop.getId(), customerId, window[0], window[1])
                .stream()
                .map(this::toCheckInResponse)
                .toList();
    }

    @Transactional
    public CheckInAppointmentResponse confirmCheckIn(String token, UserPrincipal customerPrincipal, UUID appointmentId) {
        Shop shop = requireDiscoverableShopByToken(token);
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));

        if (!appt.getShop().getId().equals(shop.getId())) {
            throw new BadRequestException("This appointment does not belong to this shop");
        }
        if (appt.getCustomer() == null || !appt.getCustomer().getId().equals(customerPrincipal.getId())) {
            throw new ForbiddenException("You can only check in your own appointment");
        }
        if (appt.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed appointments can be checked in");
        }

        // Idempotent: if already checked in, return the existing timestamp cleanly
        if (appt.getCheckedInAt() != null) {
            return toCheckInResponse(appt);
        }

        Instant now = clock.instant();
        Instant[] window = computeEligibilityWindow(shop, now);
        if (appt.getStartTime().isBefore(window[0]) || appt.getStartTime().isAfter(window[1])) {
            throw new BadRequestException("This appointment is outside today's check-in window");
        }

        appt.setCheckedInAt(now);
        appt = appointmentRepository.save(appt);

        User customer = userService.findByIdOrThrow(customerPrincipal.getId());
        historyRepository.save(new AppointmentStatusHistory(
                appt,
                AppointmentStatus.CONFIRMED,
                AppointmentStatus.CONFIRMED,
                appt.getStartTime(),
                appt.getStartTime(),
                customer,
                "Customer checked in via shop QR"
        ));

        String serviceLabel = formatServiceLabel(appt);
        notificationService.notifyUser(
                shop.getOwner(),
                NotificationType.CUSTOMER_CHECKED_IN,
                "Customer Checked In",
                customer.getFullName() + " checked in for " + serviceLabel
                        + " (Ref: " + appt.getBookingReference() + ") assigned to "
                        + appt.getEmployee().getFullName() + ".",
                "APPOINTMENT",
                appt.getId()
        );

        return toCheckInResponse(appt);
    }

    private Shop requireDiscoverableShopByToken(String token) {
        if (token == null || token.isBlank()) {
            throw new ResourceNotFoundException("Invalid check-in QR code");
        }
        Shop shop = shopRepository.findByCheckInToken(token.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Invalid check-in QR code"));
        if (!shop.isPubliclyDiscoverable()) {
            throw new ResourceNotFoundException("This shop is not currently accepting check-ins");
        }
        return shop;
    }

    /**
     * Allows check-in for any confirmed appointment occurring today in the shop's timezone,
     * plus a +/-2 hour rolling buffer around midnight edge cases.
     */
    private Instant[] computeEligibilityWindow(Shop shop, Instant now) {
        ZoneId zone = ZoneId.of(shop.getTimezone());
        LocalDate today = now.atZone(zone).toLocalDate();
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1);

        Instant start = dayStart.isBefore(now.minus(LATE_GRACE)) ? dayStart : now.minus(LATE_GRACE);
        Instant end = dayEnd.isAfter(now.plus(EARLY_BUFFER)) ? dayEnd : now.plus(EARLY_BUFFER);
        return new Instant[]{start, end};
    }

    private String formatServiceLabel(Appointment appt) {
        List<AppointmentServiceItem> items = serviceItemRepository.findByAppointmentIdOrderBySortOrderAsc(appt.getId());
        if (items == null || items.isEmpty()) {
            return appt.getService().getName();
        }
        return items.stream()
                .map(AppointmentServiceItem::getServiceNameSnapshot)
                .collect(Collectors.joining(" + "));
    }

    private CheckInAppointmentResponse toCheckInResponse(Appointment appt) {
        return new CheckInAppointmentResponse(
                appt.getId(),
                appt.getBookingReference(),
                formatServiceLabel(appt),
                appt.getEmployee().getFullName(),
                appt.getStartTime(),
                appt.getEndTime(),
                appt.getDurationMinutesSnapshot(),
                appt.getPriceSnapshot(),
                appt.getCheckedInAt() != null,
                appt.getCheckedInAt()
        );
    }
}
