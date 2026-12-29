-- =============================================================================
-- V15: Permanent shop QR check-in token + appointment checked_in_at timestamp
-- =============================================================================

ALTER TABLE shops
    ADD COLUMN check_in_token VARCHAR(64);

UPDATE shops
SET check_in_token = replace(gen_random_uuid()::text, '-', '')
WHERE check_in_token IS NULL;

ALTER TABLE shops
    ALTER COLUMN check_in_token SET NOT NULL;

ALTER TABLE shops
    ADD CONSTRAINT uq_shops_check_in_token UNIQUE (check_in_token);

ALTER TABLE appointments
    ADD COLUMN checked_in_at TIMESTAMPTZ;

CREATE INDEX idx_appointments_shop_checked_in
    ON appointments (shop_id, checked_in_at)
    WHERE checked_in_at IS NOT NULL;

ALTER TABLE notifications
    DROP CONSTRAINT IF EXISTS chk_notifications_type;

ALTER TABLE notifications
    ADD CONSTRAINT chk_notifications_type CHECK (
        type IN (
            'BOOKING_CONFIRMED',
            'BOOKING_CANCELLED',
            'BOOKING_RESCHEDULED',
            'BOOKING_COMPLETED',
            'BOOKING_NO_SHOW',
            'BOOKING_REMINDER',
            'CUSTOMER_CHECKED_IN',
            'SHOP_PENDING_APPROVAL',
            'SHOP_APPROVED',
            'SHOP_REJECTED',
            'REVIEW_RECEIVED',
            'COMPLAINT_UPDATED',
            'SYSTEM'
        )
    );
