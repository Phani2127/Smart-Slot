package com.smartslot.notification.reminder.entity;

import com.smartslot.appointment.entity.Appointment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "appointment_reminders",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_appt_reminder_unique",
                columnNames = {"appointment_id", "reminder_type", "channel", "scheduled_start_time"}
        )
)
public class AppointmentReminderLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;

    @Enumerated(EnumType.STRING)
    @Column(name = "reminder_type", nullable = false, length = 32)
    private ReminderType reminderType;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 20)
    private ReminderChannel channel;

    @Column(name = "scheduled_start_time", nullable = false)
    private Instant scheduledStartTime;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    protected AppointmentReminderLog() {
    }

    public AppointmentReminderLog(Appointment appointment,
                                  ReminderType reminderType,
                                  ReminderChannel channel,
                                  Instant scheduledStartTime,
                                  Instant sentAt) {
        this.appointment = appointment;
        this.reminderType = reminderType;
        this.channel = channel;
        this.scheduledStartTime = scheduledStartTime;
        this.sentAt = sentAt;
    }

    public UUID getId() {
        return id;
    }

    public Appointment getAppointment() {
        return appointment;
    }

    public ReminderType getReminderType() {
        return reminderType;
    }

    public ReminderChannel getChannel() {
        return channel;
    }

    public Instant getScheduledStartTime() {
        return scheduledStartTime;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
