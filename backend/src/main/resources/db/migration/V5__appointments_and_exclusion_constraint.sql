-- =============================================================================
-- V5: Appointments, GiST Anti-Double-Booking Exclusion Constraint & Audit Trail
-- =============================================================================

-- -----------------------------------------------------------------------------
-- appointments
-- -----------------------------------------------------------------------------
CREATE TABLE appointments (
    id                          UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_reference           VARCHAR(20)     NOT NULL,
    shop_id                     UUID            NOT NULL,
    service_id                  UUID            NOT NULL,
    employee_id                 UUID            NOT NULL,
    customer_id                 UUID,
    booking_source              VARCHAR(20)     NOT NULL DEFAULT 'ONLINE',
    guest_name                  VARCHAR(120),
    guest_phone                 VARCHAR(20),
    guest_email                 VARCHAR(255),
    start_time                  TIMESTAMPTZ     NOT NULL,
    end_time                    TIMESTAMPTZ     NOT NULL,
    -- Half-open '[)' range allows back-to-back bookings (10:00-10:30 & 10:30-11:00)
    time_range                  TSTZRANGE       GENERATED ALWAYS AS (tstzrange(start_time, end_time, '[)')) STORED,
    duration_minutes_snapshot   INT             NOT NULL,
    price_snapshot              NUMERIC(12, 2)  NOT NULL,
    status                      VARCHAR(20)     NOT NULL DEFAULT 'CONFIRMED',
    customer_notes              TEXT,
    cancellation_reason         TEXT,
    rescheduled_from_id         UUID,
    reschedule_count            INT             NOT NULL DEFAULT 0,
    cancelled_by                UUID,
    created_at                  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at                  TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_appointments_booking_ref UNIQUE (booking_reference),
    CONSTRAINT fk_appointments_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE RESTRICT,
    -- Composite FKs enforce that service & employee belong to the exact same shop
    CONSTRAINT fk_appointments_service_shop FOREIGN KEY (service_id, shop_id)
        REFERENCES shop_services (id, shop_id) ON DELETE RESTRICT,
    CONSTRAINT fk_appointments_employee_shop FOREIGN KEY (employee_id, shop_id)
        REFERENCES employees (id, shop_id) ON DELETE RESTRICT,
    CONSTRAINT fk_appointments_customer FOREIGN KEY (customer_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_appointments_rescheduled_from FOREIGN KEY (rescheduled_from_id)
        REFERENCES appointments (id) ON DELETE SET NULL,
    CONSTRAINT fk_appointments_cancelled_by FOREIGN KEY (cancelled_by)
        REFERENCES users (id) ON DELETE SET NULL,

    CONSTRAINT chk_appointments_source CHECK (booking_source IN ('ONLINE', 'WALK_IN')),
    CONSTRAINT chk_appointments_status CHECK (status IN ('CONFIRMED', 'CANCELLED', 'COMPLETED', 'NO_SHOW')),
    CONSTRAINT chk_appointments_time_order CHECK (end_time > start_time),
    CONSTRAINT chk_appointments_duration_snapshot CHECK (duration_minutes_snapshot > 0),
    CONSTRAINT chk_appointments_price_snapshot CHECK (price_snapshot >= 0.00),
    CONSTRAINT chk_appointments_reschedule_count CHECK (reschedule_count >= 0),
    CONSTRAINT chk_appointments_customer_or_guest CHECK (
        (booking_source = 'ONLINE' AND customer_id IS NOT NULL)
        OR
        (booking_source = 'WALK_IN' AND (customer_id IS NOT NULL OR btrim(COALESCE(guest_name, '')) <> ''))
    )
);

-- Core database-level concurrency guard:
-- Two CONFIRMED appointments for the same employee can NEVER overlap.
-- Raises PostgreSQL SQLState 23P01 (exclusion_violation) -> map to HTTP 409 Conflict.
ALTER TABLE appointments
    ADD CONSTRAINT excl_employee_no_overlap
    EXCLUDE USING gist (
        employee_id WITH =,
        time_range  WITH &&
    )
    WHERE (status = 'CONFIRMED');

-- Query & dashboard indexes
CREATE INDEX idx_appointments_shop_start ON appointments (shop_id, start_time);
CREATE INDEX idx_appointments_shop_status_start ON appointments (shop_id, status, start_time);
CREATE INDEX idx_appointments_employee_start ON appointments (employee_id, start_time)
    WHERE status = 'CONFIRMED';
CREATE INDEX idx_appointments_customer_start ON appointments (customer_id, start_time DESC)
    WHERE customer_id IS NOT NULL;
CREATE INDEX idx_appointments_service ON appointments (service_id);
CREATE INDEX idx_appointments_status_start ON appointments (status, start_time);

CREATE TRIGGER trg_appointments_updated_at
    BEFORE UPDATE ON appointments
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

-- -----------------------------------------------------------------------------
-- appointment_status_history (immutable audit trail)
-- -----------------------------------------------------------------------------
CREATE TABLE appointment_status_history (
    id              UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id  UUID            NOT NULL,
    old_status      VARCHAR(20),
    new_status      VARCHAR(20)     NOT NULL,
    old_start_time  TIMESTAMPTZ,
    new_start_time  TIMESTAMPTZ,
    changed_by      UUID            NOT NULL,
    note            TEXT,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT fk_appt_history_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (id) ON DELETE CASCADE,
    CONSTRAINT fk_appt_history_changed_by FOREIGN KEY (changed_by)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_appt_history_old_status CHECK (
        old_status IS NULL OR old_status IN ('CONFIRMED', 'CANCELLED', 'COMPLETED', 'NO_SHOW')
    ),
    CONSTRAINT chk_appt_history_new_status CHECK (
        new_status IN ('CONFIRMED', 'CANCELLED', 'COMPLETED', 'NO_SHOW')
    )
);

CREATE INDEX idx_appt_history_appointment ON appointment_status_history (appointment_id, created_at);
