-- Tracks sent appointment reminders so customers never receive duplicates for the same slot.
-- Including scheduled_start_time in the unique constraint ensures rescheduled bookings
-- automatically qualify for fresh same-day and 30-minute reminders.
CREATE TABLE IF NOT EXISTS appointment_reminders (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id       UUID NOT NULL REFERENCES appointments (id) ON DELETE CASCADE,
    reminder_type        VARCHAR(32) NOT NULL,
    channel              VARCHAR(20) NOT NULL,
    scheduled_start_time TIMESTAMPTZ NOT NULL,
    sent_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_appt_reminder_unique
        UNIQUE (appointment_id, reminder_type, channel, scheduled_start_time),
    CONSTRAINT chk_reminder_type
        CHECK (reminder_type IN ('SAME_DAY', 'THIRTY_MIN_BEFORE')),
    CONSTRAINT chk_reminder_channel
        CHECK (channel IN ('IN_APP_EMAIL', 'SMS', 'PUSH'))
);

CREATE INDEX IF NOT EXISTS idx_appointments_confirmed_start_time
    ON appointments (start_time)
    WHERE status = 'CONFIRMED' AND customer_id IS NOT NULL;
