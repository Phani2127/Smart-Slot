package com.smartslot.appointment.service;

import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.dto.BookAppointmentRequest;
import com.smartslot.appointment.dto.CancelRequest;
import com.smartslot.appointment.dto.RescheduleRequest;
import com.smartslot.appointment.dto.UpdateAppointmentStatusRequest;
import com.smartslot.appointment.dto.WalkInAppointmentRequest;
import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.entity.AppointmentStatusHistory;
import com.smartslot.appointment.entity.BookingSource;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.repository.AppointmentServiceItemRepository;
import com.smartslot.appointment.repository.AppointmentStatusHistoryRepository;
import com.smartslot.availability.service.AvailabilityConfigService;
import com.smartslot.category.entity.Category;
import com.smartslot.employee.entity.Employee;
import com.smartslot.employee.repository.EmployeeRepository;
import com.smartslot.employee.repository.EmployeeServiceMappingRepository;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.security.OwnershipValidator;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.service.service.ShopServiceManager;
import com.smartslot.shop.entity.ApprovalStatus;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-23T08:00:00Z");

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentServiceItemRepository serviceItemRepository;
    @Mock private AppointmentStatusHistoryRepository historyRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private EmployeeServiceMappingRepository mappingRepository;
    @Mock private ShopService shopService;
    @Mock private ShopServiceManager shopServiceManager;
    @Mock private UserService userService;
    @Mock private AvailabilityConfigService availabilityConfigService;
    @Mock private NotificationService notificationService;

    private AppointmentService appointmentService;

    private User owner;
    private User customer;
    private Shop shop;
    private ShopServiceEntity svc;
    private Employee emp1;
    private Employee emp2;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        appointmentService = new AppointmentService(
                appointmentRepository, serviceItemRepository, historyRepository, employeeRepository, mappingRepository,
                shopService, shopServiceManager, userService, availabilityConfigService,
                notificationService, new OwnershipValidator(), clock
        );

        owner = new User("owner@smartslot.local", "h", "Owner Name", null, Role.SHOP_OWNER);
        owner.setId(UUID.randomUUID());

        customer = new User("cust@smartslot.local", "h", "Customer Name", null, Role.CUSTOMER);
        customer.setId(UUID.randomUUID());

        Category cat = new Category("Salon", "salon", null, null);
        cat.setId(UUID.randomUUID());

        shop = new Shop(owner, cat, "Style Studio", "12 Main St", "Downtown", "City", "ST", "10001",
                new BigDecimal("12.971600"), new BigDecimal("77.594600"));
        shop.setId(UUID.randomUUID());
        shop.setTimezone("UTC");
        shop.setApprovalStatus(ApprovalStatus.APPROVED);
        shop.setMinBookingLeadMinutes(30);
        shop.setMaxAdvanceBookingDays(30);
        shop.setCancellationCutoffMinutes(120);

        svc = new ShopServiceEntity(shop, "Haircut", null, new BigDecimal("500.00"), 30);
        svc.setId(UUID.randomUUID());

        emp1 = new Employee(shop, "Alice", "Stylist", null, null);
        emp1.setId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        emp2 = new Employee(shop, "Bob", "Stylist", null, null);
        emp2.setId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    }

    @Test
    void bookOnlineCreatesAppointmentSnapshotsAndNotifies() {
        Instant start = NOW.plus(4, ChronoUnit.HOURS);
        when(userService.findByIdOrThrow(customer.getId())).thenReturn(customer);
        when(shopService.requirePublicShop(shop.getId())).thenReturn(shop);
        when(shopServiceManager.findByIdAndShopOrThrow(svc.getId(), shop.getId())).thenReturn(svc);
        when(employeeRepository.findByIdAndShopIdForUpdate(emp1.getId(), shop.getId())).thenReturn(Optional.of(emp1));
        when(mappingRepository.existsByEmployeeIdAndServiceIdAndShopIdAndAvailableTrue(emp1.getId(), svc.getId(), shop.getId()))
                .thenReturn(true);
        when(availabilityConfigService.isEmployeeScheduleOpenForSlot(shop, emp1, start, start.plus(30, ChronoUnit.MINUTES), null))
                .thenReturn(true);
        when(appointmentRepository.existsByBookingReference(any())).thenReturn(false);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AppointmentResponse res = appointmentService.bookOnline(
                UserPrincipal.from(customer),
                new BookAppointmentRequest(shop.getId(), svc.getId(), emp1.getId(), start, "Fade please")
        );

        assertEquals(AppointmentStatus.CONFIRMED, res.status());
        assertEquals(BookingSource.ONLINE, res.bookingSource());
        assertEquals(30, res.durationMinutesSnapshot());
        assertEquals(new BigDecimal("500.00"), res.priceSnapshot());
        assertEquals(emp1.getId(), res.employeeId());
        verify(historyRepository).save(any(AppointmentStatusHistory.class));
        verify(notificationService).notifyUser(eq(customer), eq(NotificationType.BOOKING_CONFIRMED), any(), any(), eq("APPOINTMENT"), any());
        verify(notificationService).notifyUser(eq(owner), eq(NotificationType.BOOKING_CONFIRMED), any(), any(), eq("APPOINTMENT"), any());
    }

    @Test
    void bookOnlineThrowsConflictWhenSlotNoLongerAvailable() {
        Instant start = NOW.plus(4, ChronoUnit.HOURS);
        when(userService.findByIdOrThrow(customer.getId())).thenReturn(customer);
        when(shopService.requirePublicShop(shop.getId())).thenReturn(shop);
        when(shopServiceManager.findByIdAndShopOrThrow(svc.getId(), shop.getId())).thenReturn(svc);
        when(employeeRepository.findByIdAndShopIdForUpdate(emp1.getId(), shop.getId())).thenReturn(Optional.of(emp1));
        when(mappingRepository.existsByEmployeeIdAndServiceIdAndShopIdAndAvailableTrue(emp1.getId(), svc.getId(), shop.getId()))
                .thenReturn(true);
        when(availabilityConfigService.isEmployeeScheduleOpenForSlot(shop, emp1, start, start.plus(30, ChronoUnit.MINUTES), null))
                .thenReturn(false);

        assertThrows(ConflictException.class, () -> appointmentService.bookOnline(
                UserPrincipal.from(customer),
                new BookAppointmentRequest(shop.getId(), svc.getId(), emp1.getId(), start, null)
        ));
    }

    @Test
    void bookOnlineAnyEmployeeAssignsLeastBookedEmployee() {
        Instant start = NOW.plus(4, ChronoUnit.HOURS);
        when(userService.findByIdOrThrow(customer.getId())).thenReturn(customer);
        when(shopService.requirePublicShop(shop.getId())).thenReturn(shop);
        when(shopServiceManager.findByIdAndShopOrThrow(svc.getId(), shop.getId())).thenReturn(svc);
        when(employeeRepository.findEligibleForService(shop.getId(), svc.getId())).thenReturn(List.of(emp1, emp2));
        when(employeeRepository.findByIdAndShopIdForUpdate(emp1.getId(), shop.getId())).thenReturn(Optional.of(emp1));
        when(employeeRepository.findByIdAndShopIdForUpdate(emp2.getId(), shop.getId())).thenReturn(Optional.of(emp2));
        when(appointmentRepository.countConfirmedByEmployeeInWindow(any(), any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{emp1.getId(), 5L}, new Object[]{emp2.getId(), 1L}));
        when(availabilityConfigService.isEmployeeScheduleOpenForSlot(shop, emp2, start, start.plus(30, ChronoUnit.MINUTES), null))
                .thenReturn(true);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AppointmentResponse res = appointmentService.bookOnline(
                UserPrincipal.from(customer),
                new BookAppointmentRequest(shop.getId(), svc.getId(), null, start, null)
        );
        assertEquals(emp2.getId(), res.employeeId());
    }

    @Test
    void createWalkInSupportsGuestAndRejectsMissingCustomerAndGuest() {
        Instant start = NOW.plus(1, ChronoUnit.HOURS);
        when(shopService.requireOwnedShop(any(), eq(shop.getId()))).thenReturn(shop);
        when(userService.findByIdOrThrow(owner.getId())).thenReturn(owner);
        when(shopServiceManager.findByIdAndShopOrThrow(svc.getId(), shop.getId())).thenReturn(svc);

        assertThrows(BadRequestException.class, () -> appointmentService.createWalkIn(
                UserPrincipal.from(owner),
                new WalkInAppointmentRequest(shop.getId(), svc.getId(), emp1.getId(), null, "  ", null, null, start, null)
        ));

        when(employeeRepository.findByIdAndShopIdForUpdate(emp1.getId(), shop.getId())).thenReturn(Optional.of(emp1));
        when(mappingRepository.existsByEmployeeIdAndServiceIdAndShopIdAndAvailableTrue(emp1.getId(), svc.getId(), shop.getId()))
                .thenReturn(true);
        when(availabilityConfigService.isEmployeeScheduleOpenForSlot(shop, emp1, start, start.plus(30, ChronoUnit.MINUTES), null))
                .thenReturn(true);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AppointmentResponse res = appointmentService.createWalkIn(
                UserPrincipal.from(owner),
                new WalkInAppointmentRequest(shop.getId(), svc.getId(), emp1.getId(), null, "Walk-In Guest", "9999999999", null, start, null)
        );
        assertEquals(BookingSource.WALK_IN, res.bookingSource());
        assertNull(res.customerId());
        assertEquals("Walk-In Guest", res.guestName());
    }

    @Test
    void cancelByCustomerEnforcesCutoff() {
        Appointment insideCutoff = new Appointment("SS-11111111", shop, svc, emp1, customer,
                BookingSource.ONLINE, NOW.plus(60, ChronoUnit.MINUTES), NOW.plus(90, ChronoUnit.MINUTES), 30, svc.getPrice());
        insideCutoff.setId(UUID.randomUUID());
        when(appointmentRepository.findById(insideCutoff.getId())).thenReturn(Optional.of(insideCutoff));

        assertThrows(BadRequestException.class, () -> appointmentService.cancelByCustomer(
                UserPrincipal.from(customer), insideCutoff.getId(), new CancelRequest("Changed plans")));

        Appointment outsideCutoff = new Appointment("SS-22222222", shop, svc, emp1, customer,
                BookingSource.ONLINE, NOW.plus(180, ChronoUnit.MINUTES), NOW.plus(210, ChronoUnit.MINUTES), 30, svc.getPrice());
        outsideCutoff.setId(UUID.randomUUID());
        when(appointmentRepository.findById(outsideCutoff.getId())).thenReturn(Optional.of(outsideCutoff));
        when(userService.findByIdOrThrow(customer.getId())).thenReturn(customer);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        AppointmentResponse res = appointmentService.cancelByCustomer(
                UserPrincipal.from(customer), outsideCutoff.getId(), new CancelRequest("Need to cancel"));
        assertEquals(AppointmentStatus.CANCELLED, res.status());
    }

    @Test
    void rescheduleEnforcesMaxLimitAndLogsOldAndNewStartTimes() {
        Instant oldStart = NOW.plus(6, ChronoUnit.HOURS);
        Instant newStart = NOW.plus(8, ChronoUnit.HOURS);
        Appointment appt = new Appointment("SS-33333333", shop, svc, emp1, customer,
                BookingSource.ONLINE, oldStart, oldStart.plus(30, ChronoUnit.MINUTES), 30, svc.getPrice());
        appt.setId(UUID.randomUUID());
        appt.setRescheduleCount(1);

        when(appointmentRepository.findById(appt.getId())).thenReturn(Optional.of(appt));
        when(employeeRepository.findByIdAndShopIdForUpdate(emp1.getId(), shop.getId())).thenReturn(Optional.of(emp1));
        when(mappingRepository.existsByEmployeeIdAndServiceIdAndShopIdAndAvailableTrue(emp1.getId(), svc.getId(), shop.getId()))
                .thenReturn(true);
        when(availabilityConfigService.isEmployeeScheduleOpenForSlot(shop, emp1, newStart, newStart.plus(30, ChronoUnit.MINUTES), appt.getId()))
                .thenReturn(true);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userService.findByIdOrThrow(customer.getId())).thenReturn(customer);

        AppointmentResponse res = appointmentService.rescheduleByCustomer(
                UserPrincipal.from(customer), appt.getId(), new RescheduleRequest(newStart, null, "Later please"));
        assertEquals(2, res.rescheduleCount());
        assertEquals(newStart, res.startTime());

        ArgumentCaptor<AppointmentStatusHistory> hist = ArgumentCaptor.forClass(AppointmentStatusHistory.class);
        verify(historyRepository).save(hist.capture());
        assertEquals(oldStart, hist.getValue().getOldStartTime());
        assertEquals(newStart, hist.getValue().getNewStartTime());

        // 3rd reschedule must be rejected
        assertThrows(BadRequestException.class, () -> appointmentService.rescheduleByCustomer(
                UserPrincipal.from(customer), appt.getId(), new RescheduleRequest(newStart.plus(2, ChronoUnit.HOURS), null, null)));
    }

    @Test
    void statusTransitionValidatesStartTimeAndTerminalStates() {
        Appointment futureAppt = new Appointment("SS-44444444", shop, svc, emp1, customer,
                BookingSource.ONLINE, NOW.plus(2, ChronoUnit.HOURS), NOW.plus(150, ChronoUnit.MINUTES), 30, svc.getPrice());
        futureAppt.setId(UUID.randomUUID());
        when(appointmentRepository.findById(futureAppt.getId())).thenReturn(Optional.of(futureAppt));

        assertThrows(BadRequestException.class, () -> appointmentService.updateStatusByOwnerOrAdmin(
                UserPrincipal.from(owner), futureAppt.getId(), new UpdateAppointmentStatusRequest(AppointmentStatus.COMPLETED, null)));

        Appointment startedAppt = new Appointment("SS-55555555", shop, svc, emp1, customer,
                BookingSource.ONLINE, NOW.minus(1, ChronoUnit.HOURS), NOW.minus(30, ChronoUnit.MINUTES), 30, svc.getPrice());
        startedAppt.setId(UUID.randomUUID());
        when(appointmentRepository.findById(startedAppt.getId())).thenReturn(Optional.of(startedAppt));
        when(userService.findByIdOrThrow(owner.getId())).thenReturn(owner);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        AppointmentResponse completed = appointmentService.updateStatusByOwnerOrAdmin(
                UserPrincipal.from(owner), startedAppt.getId(), new UpdateAppointmentStatusRequest(AppointmentStatus.COMPLETED, "Done"));
        assertEquals(AppointmentStatus.COMPLETED, completed.status());

        // Cannot transition from terminal COMPLETED status
        assertThrows(BadRequestException.class, () -> appointmentService.updateStatusByOwnerOrAdmin(
                UserPrincipal.from(owner), startedAppt.getId(), new UpdateAppointmentStatusRequest(AppointmentStatus.NO_SHOW, null)));
    }
}
