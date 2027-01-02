package com.smartslot.notification.reminder.service;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.reminder.channel.PushNotificationSender;
import com.smartslot.notification.reminder.channel.SmsNotificationSender;
import com.smartslot.notification.reminder.entity.AppointmentReminderLog;
import com.smartslot.notification.reminder.entity.ReminderChannel;
import com.smartslot.notification.reminder.entity.ReminderType;
import com.smartslot.notification.reminder.repository.AppointmentReminderLogRepository;
import com.smartslot.notification.service.NotificationChannelEvent;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.shop.entity.Shop;
import com.smartslot.user.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Evaluates confirmed upcoming customer appointments and dispatches two idempotent reminders:
 * 1. SAME_DAY — on the appointment's local day (from configured morning hour, default 08:00),
 *    when the appointment is still more than 30 minutes away.
 * 2. THIRTY_MIN_BEFORE — within 30 minutes of the appointment start time.
 */
@Service
public class AppointmentReminderService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentReminderService.class);
    private static final Duration LOOKAHEAD_WINDOW = Duration.ofHours(36);
    private static final long THIRTY_MIN_THRESHOLD = 30L;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final AppointmentRepository appointmentRepository;
    private final AppointmentReminderLogRepository reminderLogRepository;
    private final NotificationService notificationService;
    private final SmsNotificationSender smsSender;
    private final PushNotificationSender pushSender;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final int sameDayHour;
    private final boolean smsEnabled;
    private final boolean pushEnabled;

    /** Backwards-compatible constructor for unit tests without event publisher wiring. */
    public AppointmentReminderService(
            AppointmentRepository appointmentRepository,
            AppointmentReminderLogRepository reminderLogRepository,
            NotificationService notificationService,
            SmsNotificationSender smsSender,
            PushNotificationSender pushSender,
            Clock clock,
            int sameDayHour,
            boolean smsEnabled,
            boolean pushEnabled) {
        this(appointmentRepository, reminderLogRepository, notificationService,
                smsSender, pushSender, null, clock, sameDayHour, smsEnabled, pushEnabled);
    }

    @Autowired
    public AppointmentReminderService(
            AppointmentRepository appointmentRepository,
            AppointmentReminderLogRepository reminderLogRepository,
            NotificationService notificationService,
            SmsNotificationSender smsSender,
            PushNotificationSender pushSender,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            @Value("${app.reminders.same-day-hour:8}") int sameDayHour,
            @Value("${app.notifications.sms-enabled:false}") boolean smsEnabled,
            @Value("${app.notifications.push-enabled:false}") boolean pushEnabled) {
        this.appointmentRepository = appointmentRepository;
        this.reminderLogRepository = reminderLogRepository;
        this.notificationService = notificationService;
        this.smsSender = smsSender;
        this.pushSender = pushSender;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.sameDayHour = sameDayHour;
        this.smsEnabled = smsEnabled;
        this.pushEnabled = pushEnabled;
    }

    @Transactional
    public int processDueReminders() {
        Instant now = Instant.now(clock);
        Instant horizon = now.plus(LOOKAHEAD_WINDOW);

        List<Appointment> upcoming = appointmentRepository
                .findConfirmedCustomerAppointmentsInWindow(now, horizon);

        int dispatched = 0;
        for (Appointment appt : upcoming) {
            ReminderType dueType = resolveDueReminderType(appt, now);
            if (dueType == null) {
                continue;
            }
            dispatched += dispatchForAllChannels(appt, dueType, now);
        }

        if (dispatched > 0) {
            log.info("Dispatched {} appointment reminder notification(s)", dispatched);
        }
        return dispatched;
    }

    private ReminderType resolveDueReminderType(Appointment appt, Instant now) {
        long minutesUntil = Duration.between(now, appt.getStartTime()).toMinutes();
        if (minutesUntil < 0) {
            return null;
        }
        if (minutesUntil <= THIRTY_MIN_THRESHOLD) {
            return ReminderType.THIRTY_MIN_BEFORE;
        }

        ZoneId shopZone = ZoneId.of(appt.getShop().getTimezone());
        ZonedDateTime nowLocal = now.atZone(shopZone);
        ZonedDateTime apptLocal = appt.getStartTime().atZone(shopZone);

        boolean isSameLocalDay = nowLocal.toLocalDate().equals(apptLocal.toLocalDate());
        boolean pastMorningHour = nowLocal.getHour() >= sameDayHour;
        if (isSameLocalDay && pastMorningHour) {
            return ReminderType.SAME_DAY;
        }
        return null;
    }

    private int dispatchForAllChannels(Appointment appt, ReminderType type, Instant now) {
        User customer = appt.getCustomer();
        Shop shop = appt.getShop();
        ZoneId zone = ZoneId.of(shop.getTimezone());
        ZonedDateTime apptLocal = appt.getStartTime().atZone(zone);

        String title = type == ReminderType.THIRTY_MIN_BEFORE
                ? "Appointment in 30 Minutes"
                : "Reminder: Appointment Today";

        String whenText = type == ReminderType.THIRTY_MIN_BEFORE
                ? "at " + apptLocal.format(TIME_FMT) + " (in about 30 minutes)"
                : "today at " + apptLocal.format(TIME_FMT) + " (" + apptLocal.format(DATE_TIME_FMT) + ")";

        String message = "Hi " + customer.getFullName() + ", reminder for your "
                + appt.getService().getName() + " appointment at " + shop.getName()
                + " with " + appt.getEmployee().getFullName() + " " + whenText
                + ". Ref: " + appt.getBookingReference() + ".";

        int count = 0;

        // 1. In-App + async post-commit Email (always enabled via NotificationService)
        if (claimAndRecord(appt, type, ReminderChannel.IN_APP_EMAIL, now)) {
            notificationService.notifyUser(
                    customer,
                    NotificationType.BOOKING_REMINDER,
                    title,
                    message,
                    "APPOINTMENT",
                    appt.getId()
            );
            count++;
        }

        // 2. Pluggable SMS reminder (routed via Kafka when KAFKA_ENABLED=true, or direct otherwise)
        if (smsEnabled && customer.getPhone() != null && !customer.getPhone().isBlank()) {
            if (claimAndRecord(appt, type, ReminderChannel.SMS, now)) {
                if (eventPublisher != null) {
                    eventPublisher.publishEvent(new NotificationChannelEvent(
                            customer.getId(),
                            customer.getEmail(),
                            customer.getFullName(),
                            customer.getPhone(),
                            NotificationChannelEvent.Channel.SMS,
                            NotificationType.BOOKING_REMINDER,
                            title,
                            message
                    ));
                } else {
                    smsSender.send(customer.getPhone(), message);
                }
                count++;
            }
        }

        // 3. Pluggable Push reminder (routed via Kafka when KAFKA_ENABLED=true, or direct otherwise)
        if (pushEnabled) {
            if (claimAndRecord(appt, type, ReminderChannel.PUSH, now)) {
                if (eventPublisher != null) {
                    eventPublisher.publishEvent(new NotificationChannelEvent(
                            customer.getId(),
                            customer.getEmail(),
                            customer.getFullName(),
                            customer.getPhone(),
                            NotificationChannelEvent.Channel.PUSH,
                            NotificationType.BOOKING_REMINDER,
                            title,
                            message
                    ));
                } else {
                    pushSender.send(customer.getId(), title, message);
                }
                count++;
            }
        }

        return count;
    }

    private boolean claimAndRecord(Appointment appt, ReminderType type, ReminderChannel channel, Instant now) {
        if (reminderLogRepository.existsByAppointmentIdAndReminderTypeAndChannelAndScheduledStartTime(
                appt.getId(), type, channel, appt.getStartTime())) {
            return false;
        }
        try {
            reminderLogRepository.saveAndFlush(new AppointmentReminderLog(
                    appt, type, channel, appt.getStartTime(), now
            ));
            return true;
        } catch (DataIntegrityViolationException ex) {
            // Another instance already claimed this exact reminder slot
            return false;
        }
    }
}
