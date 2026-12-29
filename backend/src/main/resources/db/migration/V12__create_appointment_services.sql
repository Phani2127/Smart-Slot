-- Supports booking multiple services in a single appointment while preserving
-- appointments.service_id (primary service) and the existing GiST overlap constraint.
CREATE TABLE IF NOT EXISTS appointment_services (
    id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id            UUID NOT NULL REFERENCES appointments (id) ON DELETE CASCADE,
    service_id                UUID NOT NULL REFERENCES shop_services (id),
    service_name_snapshot     VARCHAR(150) NOT NULL,
    duration_minutes_snapshot INT NOT NULL,
    price_snapshot            NUMERIC(12, 2) NOT NULL,
    sort_order                INT NOT NULL DEFAULT 0,
    CONSTRAINT uq_appointment_service UNIQUE (appointment_id, service_id),
    CONSTRAINT chk_appt_service_duration_pos CHECK (duration_minutes_snapshot > 0),
    CONSTRAINT chk_appt_service_price_nonneg CHECK (price_snapshot >= 0)
);

CREATE INDEX IF NOT EXISTS idx_appointment_services_appointment
    ON appointment_services (appointment_id, sort_order ASC);

-- Backfill existing single-service appointments so every appointment has line items
INSERT INTO appointment_services (
    appointment_id, service_id, service_name_snapshot,
    duration_minutes_snapshot, price_snapshot, sort_order
)
SELECT
    a.id,
    a.service_id,
    s.name,
    a.duration_minutes_snapshot,
    a.price_snapshot,
    0
FROM appointments a
JOIN shop_services s ON s.id = a.service_id
WHERE NOT EXISTS (
    SELECT 1 FROM appointment_services aps WHERE aps.appointment_id = a.id
);
