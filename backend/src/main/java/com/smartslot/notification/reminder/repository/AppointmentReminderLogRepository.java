package com.smartslot.notification.reminder.repository;

import com.smartslot.notification.reminder.entity.AppointmentReminderLog;
import com.smartslot.notification.reminder.entity.ReminderChannel;
import com.smartslot.notification.reminder.entity.ReminderType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface AppointmentReminderLogRepository extends JpaRepository<AppointmentReminderLog, UUID> {

    boolean existsByAppointmentIdAndReminderTypeAndChannelAndScheduledStartTime(
            UUID appointmentId,
            ReminderType reminderType,
            ReminderChannel channel,
            Instant scheduledStartTime
    );
}
