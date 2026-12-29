-- =============================================================================
-- V8: Add SHOP_PENDING_APPROVAL notification type for admin approval alerts
-- =============================================================================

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
            'SHOP_PENDING_APPROVAL',
            'SHOP_APPROVED',
            'SHOP_REJECTED',
            'REVIEW_RECEIVED',
            'COMPLAINT_UPDATED',
            'SYSTEM'
        )
    );
