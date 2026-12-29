package com.smartslot.notification.reminder.scheduler;

import com.smartslot.notification.reminder.service.AppointmentReminderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically scans for due same-day and 30-minute customer appointment reminders.
 * Disabled in the test profile via {@code app.reminders.enabled=false}.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class AppointmentReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(AppointmentReminderScheduler.class);

    private final AppointmentReminderService reminderService;

    public AppointmentReminderScheduler(AppointmentReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Scheduled(
            fixedDelayString = "${app.reminders.poll-ms:60000}",
            initialDelayString = "${app.reminders.initial-delay-ms:15000}"
    )
    public void runReminders() {
        try {
            reminderService.processDueReminders();
        } catch (Exception ex) {
            log.error("Appointment reminder job failed: {}", ex.getMessage());
        }
    }
}
