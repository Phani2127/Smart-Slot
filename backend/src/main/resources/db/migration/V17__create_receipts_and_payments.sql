-- ============================================================
-- V17: Digital Receipts, Itemized Charges, Payment History
-- ============================================================

CREATE TABLE receipts (
    id                       UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    receipt_number           VARCHAR(32)     NOT NULL UNIQUE,
    share_token              VARCHAR(48)     NOT NULL UNIQUE,
    appointment_id           UUID            NOT NULL UNIQUE REFERENCES appointments(id) ON DELETE CASCADE,
    shop_id                  UUID            NOT NULL REFERENCES shops(id) ON DELETE CASCADE,
    employee_id              UUID            REFERENCES employees(id) ON DELETE SET NULL,
    customer_id              UUID            REFERENCES users(id) ON DELETE SET NULL,
    customer_name            VARCHAR(150)    NOT NULL,
    customer_email           VARCHAR(255),
    customer_phone           VARCHAR(30),
    subtotal                 NUMERIC(10, 2)  NOT NULL CHECK (subtotal >= 0),
    discount_type            VARCHAR(12)     NOT NULL DEFAULT 'AMOUNT' CHECK (discount_type IN ('AMOUNT', 'PERCENT')),
    discount_value           NUMERIC(10, 2)  NOT NULL DEFAULT 0 CHECK (discount_value >= 0),
    discount_amount          NUMERIC(10, 2)  NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    discount_reason          VARCHAR(200),
    additional_charges_total NUMERIC(10, 2)  NOT NULL DEFAULT 0 CHECK (additional_charges_total >= 0),
    total_amount             NUMERIC(10, 2)  NOT NULL CHECK (total_amount >= 0),
    amount_paid              NUMERIC(10, 2)  NOT NULL DEFAULT 0 CHECK (amount_paid >= 0),
    balance_due              NUMERIC(10, 2)  NOT NULL DEFAULT 0 CHECK (balance_due >= 0),
    payment_status           VARCHAR(20)     NOT NULL DEFAULT 'PENDING_BILL'
        CHECK (payment_status IN ('PENDING_BILL', 'UNPAID', 'PARTIALLY_PAID', 'PAID')),
    currency                 VARCHAR(10)     NOT NULL DEFAULT 'INR',
    notes                    VARCHAR(500),
    issued_by_name           VARCHAR(150),
    issued_by_role           VARCHAR(20),
    issued_at                TIMESTAMPTZ,
    forwarded_to_owner       BOOLEAN         NOT NULL DEFAULT FALSE,
    forwarded_at             TIMESTAMPTZ,
    shared_at                TIMESTAMPTZ,
    created_at               TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_receipts_shop_created ON receipts (shop_id, created_at DESC);
CREATE INDEX idx_receipts_shop_status ON receipts (shop_id, payment_status, created_at DESC);
CREATE INDEX idx_receipts_customer_created ON receipts (customer_id, created_at DESC)
    WHERE customer_id IS NOT NULL;

CREATE TABLE receipt_items (
    id          UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    receipt_id  UUID            NOT NULL REFERENCES receipts(id) ON DELETE CASCADE,
    item_type   VARCHAR(20)     NOT NULL CHECK (item_type IN ('SERVICE', 'CHARGE')),
    label       VARCHAR(160)    NOT NULL,
    quantity    INT             NOT NULL DEFAULT 1 CHECK (quantity > 0),
    unit_price  NUMERIC(10, 2)  NOT NULL CHECK (unit_price >= 0),
    line_total  NUMERIC(10, 2)  NOT NULL CHECK (line_total >= 0),
    sort_order  INT             NOT NULL DEFAULT 0
);

CREATE INDEX idx_receipt_items_receipt ON receipt_items (receipt_id, sort_order);

CREATE TABLE receipt_payments (
    id               UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    receipt_id       UUID            NOT NULL REFERENCES receipts(id) ON DELETE CASCADE,
    amount           NUMERIC(10, 2)  NOT NULL CHECK (amount > 0),
    payment_method   VARCHAR(20)     NOT NULL CHECK (payment_method IN ('CASH', 'UPI', 'CARD', 'OTHER')),
    reference_note   VARCHAR(160),
    recorded_by_name VARCHAR(150),
    recorded_by_role VARCHAR(20),
    paid_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_receipt_payments_receipt ON receipt_payments (receipt_id, paid_at DESC);

-- Extend notification constraints for receipts & billing requests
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
            'RECEIPT_GENERATED',
            'BILLING_REQUESTED',
            'PAYMENT_RECORDED',
            'SHOP_PENDING_APPROVAL',
            'SHOP_APPROVED',
            'SHOP_REJECTED',
            'REVIEW_RECEIVED',
            'COMPLAINT_UPDATED',
            'SYSTEM'
        )
    );

ALTER TABLE notifications
    DROP CONSTRAINT IF EXISTS chk_notifications_ref_type;

ALTER TABLE notifications
    ADD CONSTRAINT chk_notifications_ref_type CHECK (
        reference_type IS NULL OR reference_type IN ('APPOINTMENT', 'SHOP', 'REVIEW', 'COMPLAINT', 'RECEIPT')
    );
