package com.smartslot.notification.reminder;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.BookingSource;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.employee.entity.Employee;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.reminder.channel.PushNotificationSender;
import com.smartslot.notification.reminder.channel.SmsNotificationSender;
import com.smartslot.notification.reminder.entity.AppointmentReminderLog;
import com.smartslot.notification.reminder.entity.ReminderChannel;
import com.smartslot.notification.reminder.entity.ReminderType;
import com.smartslot.notification.reminder.repository.AppointmentReminderLogRepository;
import com.smartslot.notification.reminder.service.AppointmentReminderService;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.shop.entity.Shop;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentReminderServiceTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentReminderLogRepository reminderLogRepository;
    @Mock private NotificationService notificationService;
    @Mock private SmsNotificationSender smsSender;
    @Mock private PushNotificationSender pushSender;

    private Appointment mockAppointment(Instant startTime, String phone) {
        User customer = new User("cust@smartslot.local", "hash", "Riya Sharma", phone, Role.CUSTOMER);
        customer.setId(UUID.randomUUID());

        Shop shop = mock(Shop.class);
        when(shop.getTimezone()).thenReturn("Asia/Kolkata");
        when(shop.getName()).thenReturn("Glow Studio");

        ShopServiceEntity service = mock(ShopServiceEntity.class);
        when(service.getName()).thenReturn("Hair Spa");

        Employee employee = mock(Employee.class);
        when(employee.getFullName()).thenReturn("Meera");

        Appointment appt = new Appointment(
                "REF12345", shop, service, employee, customer,
                BookingSource.ONLINE, startTime, startTime.plusSeconds(3600),
                60, new BigDecimal("700.00")
        );
        appt.setId(UUID.randomUUID());
        return appt;
    }

    @Test
    void sendsSameDayReminderAfterMorningHour() {
        Instant now = ZonedDateTime.of(2026, 12, 29, 8, 30, 0, 0, IST).toInstant();
        Instant apptTime = ZonedDateTime.of(2026, 12, 29, 15, 0, 0, 0, IST).toInstant();
        Appointment appt = mockAppointment(apptTime, "9876543210");

        when(appointmentRepository.findConfirmedCustomerAppointmentsInWindow(any(), any()))
                .thenReturn(List.of(appt));
        when(reminderLogRepository.existsByAppointmentIdAndReminderTypeAndChannelAndScheduledStartTime(
                appt.getId(), ReminderType.SAME_DAY, ReminderChannel.IN_APP_EMAIL, apptTime))
                .thenReturn(false);

        AppointmentReminderService service = new AppointmentReminderService(
                appointmentRepository, reminderLogRepository, notificationService,
                smsSender, pushSender, Clock.fixed(now, IST), 8, false, false
        );

        int count = service.processDueReminders();

        assertEquals(1, count);
        verify(notificationService).notifyUser(
                eq(appt.getCustomer()),
                eq(NotificationType.BOOKING_REMINDER),
                eq("Reminder: Appointment Today"),
                contains("today"),
                eq("APPOINTMENT"),
                eq(appt.getId())
        );
        verify(reminderLogRepository).saveAndFlush(any(AppointmentReminderLog.class));
        verify(smsSender, never()).send(any(), any());
        verify(pushSender, never()).send(any(), any(), any());
    }

    @Test
    void doesNotSendSameDayReminderBeforeMorningHour() {
        Instant now = ZonedDateTime.of(2026, 12, 29, 7, 30, 0, 0, IST).toInstant();
        Instant apptTime = ZonedDateTime.of(2026, 12, 29, 15, 0, 0, 0, IST).toInstant();

        Shop shop = mock(Shop.class);
        when(shop.getTimezone()).thenReturn("Asia/Kolkata");
        Appointment appt = mock(Appointment.class);
        when(appt.getStartTime()).thenReturn(apptTime);
        when(appt.getShop()).thenReturn(shop);

        when(appointmentRepository.findConfirmedCustomerAppointmentsInWindow(any(), any()))
                .thenReturn(List.of(appt));

        AppointmentReminderService service = new AppointmentReminderService(
                appointmentRepository, reminderLogRepository, notificationService,
                smsSender, pushSender, Clock.fixed(now, IST), 8, true, true
        );

        assertEquals(0, service.processDueReminders());
        verify(notificationService, never()).notifyUser(any(), any(), any(), any(), any(), any());
    }

    @Test
    void sendsThirtyMinuteReminderWithSmsAndPushWhenEnabled() {
        Instant now = ZonedDateTime.of(2026, 12, 29, 14, 35, 0, 0, IST).toInstant();
        Instant apptTime = ZonedDateTime.of(2026, 12, 29, 15, 0, 0, 0, IST).toInstant();
        Appointment appt = mockAppointment(apptTime, "9876543210");

        when(appointmentRepository.findConfirmedCustomerAppointmentsInWindow(any(), any()))
                .thenReturn(List.of(appt));

        AppointmentReminderService service = new AppointmentReminderService(
                appointmentRepository, reminderLogRepository, notificationService,
                smsSender, pushSender, Clock.fixed(now, IST), 8, true, true
        );

        int count = service.processDueReminders();

        assertEquals(3, count); // IN_APP_EMAIL + SMS + PUSH
        verify(notificationService).notifyUser(
                eq(appt.getCustomer()),
                eq(NotificationType.BOOKING_REMINDER),
                eq("Appointment in 30 Minutes"),
                contains("30 minutes"),
                eq("APPOINTMENT"),
                eq(appt.getId())
        );
        verify(smsSender).send(eq("9876543210"), contains("REF12345"));
        verify(pushSender).send(eq(appt.getCustomer().getId()), eq("Appointment in 30 Minutes"), contains("Glow Studio"));
    }

    @Test
    void skipsDuplicateReminderIfAlreadyRecorded() {
        Instant now = ZonedDateTime.of(2026, 12, 29, 14, 40, 0, 0, IST).toInstant();
        Instant apptTime = ZonedDateTime.of(2026, 12, 29, 15, 0, 0, 0, IST).toInstant();
        Appointment appt = mockAppointment(apptTime, "9876543210");

        when(appointmentRepository.findConfirmedCustomerAppointmentsInWindow(any(), any()))
                .thenReturn(List.of(appt));
        when(reminderLogRepository.existsByAppointmentIdAndReminderTypeAndChannelAndScheduledStartTime(
                appt.getId(), ReminderType.THIRTY_MIN_BEFORE, ReminderChannel.IN_APP_EMAIL, apptTime))
                .thenReturn(true);

        AppointmentReminderService service = new AppointmentReminderService(
                appointmentRepository, reminderLogRepository, notificationService,
                smsSender, pushSender, Clock.fixed(now, IST), 8, false, false
        );

        assertEquals(0, service.processDueReminders());
        verify(notificationService, never()).notifyUser(any(), any(), any(), any(), any(), any());
    }

    @Test
    void skipsSmsWhenCustomerHasNoPhone() {
        Instant now = ZonedDateTime.of(2026, 12, 29, 14, 40, 0, 0, IST).toInstant();
        Instant apptTime = ZonedDateTime.of(2026, 12, 29, 15, 0, 0, 0, IST).toInstant();
        Appointment appt = mockAppointment(apptTime, null);

        when(appointmentRepository.findConfirmedCustomerAppointmentsInWindow(any(), any()))
                .thenReturn(List.of(appt));

        AppointmentReminderService service = new AppointmentReminderService(
                appointmentRepository, reminderLogRepository, notificationService,
                smsSender, pushSender, Clock.fixed(now, IST), 8, true, true
        );

        assertEquals(2, service.processDueReminders()); // IN_APP_EMAIL + PUSH only
        verify(smsSender, never()).send(any(), any());
        verify(pushSender).send(any(), any(), any());
    }
}
