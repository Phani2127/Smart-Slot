-- =============================================================================
-- V6: Reviews (with Rating Aggregation Trigger), Complaints & Notifications
-- =============================================================================

-- -----------------------------------------------------------------------------
-- reviews (exactly one review per completed appointment)
-- -----------------------------------------------------------------------------
CREATE TABLE reviews (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id      UUID        NOT NULL,
    shop_id             UUID        NOT NULL,
    customer_id         UUID        NOT NULL,
    rating              SMALLINT    NOT NULL,
    comment             TEXT,
    owner_reply         TEXT,
    owner_replied_at    TIMESTAMPTZ,
    is_visible          BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_reviews_appointment UNIQUE (appointment_id),
    CONSTRAINT fk_reviews_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (id) ON DELETE CASCADE,
    CONSTRAINT fk_reviews_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    CONSTRAINT fk_reviews_customer FOREIGN KEY (customer_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_reviews_rating CHECK (rating BETWEEN 1 AND 5)
);

CREATE INDEX idx_reviews_shop_created ON reviews (shop_id, created_at DESC)
    WHERE is_visible = TRUE;
CREATE INDEX idx_reviews_customer ON reviews (customer_id);

CREATE TRIGGER trg_reviews_updated_at
    BEFORE UPDATE ON reviews
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

-- Maintain shops.avg_rating and shops.review_count atomically
CREATE OR REPLACE FUNCTION fn_recompute_shop_rating()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    target_shop_id UUID;
BEGIN
    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        target_shop_id := NEW.shop_id;
        UPDATE shops s
        SET avg_rating = COALESCE((
                SELECT ROUND(AVG(r.rating)::numeric, 2)
                FROM reviews r
                WHERE r.shop_id = target_shop_id AND r.is_visible = TRUE
            ), 0.00),
            review_count = (
                SELECT COUNT(*)::int
                FROM reviews r
                WHERE r.shop_id = target_shop_id AND r.is_visible = TRUE
            )
        WHERE s.id = target_shop_id;
    END IF;

    IF TG_OP = 'DELETE' OR (TG_OP = 'UPDATE' AND OLD.shop_id <> NEW.shop_id) THEN
        target_shop_id := OLD.shop_id;
        UPDATE shops s
        SET avg_rating = COALESCE((
                SELECT ROUND(AVG(r.rating)::numeric, 2)
                FROM reviews r
                WHERE r.shop_id = target_shop_id AND r.is_visible = TRUE
            ), 0.00),
            review_count = (
                SELECT COUNT(*)::int
                FROM reviews r
                WHERE r.shop_id = target_shop_id AND r.is_visible = TRUE
            )
        WHERE s.id = target_shop_id;
    END IF;

    RETURN NULL;
END;
$$;

CREATE TRIGGER trg_reviews_recompute_rating
    AFTER INSERT OR UPDATE OF rating, is_visible, shop_id OR DELETE ON reviews
    FOR EACH ROW
    EXECUTE FUNCTION fn_recompute_shop_rating();

-- -----------------------------------------------------------------------------
-- complaints (reported shops & customer complaints for admin review)
-- -----------------------------------------------------------------------------
CREATE TABLE complaints (
    id              UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id         UUID            NOT NULL,
    reporter_id     UUID            NOT NULL,
    appointment_id  UUID,
    category        VARCHAR(40)     NOT NULL,
    description     TEXT            NOT NULL,
    status          VARCHAR(20)     NOT NULL DEFAULT 'OPEN',
    admin_notes     TEXT,
    resolved_by     UUID,
    resolved_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT fk_complaints_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    CONSTRAINT fk_complaints_reporter FOREIGN KEY (reporter_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_complaints_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (id) ON DELETE SET NULL,
    CONSTRAINT fk_complaints_resolved_by FOREIGN KEY (resolved_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_complaints_category CHECK (
        category IN ('NO_SHOW_BY_SHOP', 'OVERCHARGING', 'HYGIENE', 'MISBEHAVIOR', 'FRAUD', 'OTHER')
    ),
    CONSTRAINT chk_complaints_status CHECK (
        status IN ('OPEN', 'UNDER_REVIEW', 'RESOLVED', 'DISMISSED')
    ),
    CONSTRAINT chk_complaints_desc_not_blank CHECK (btrim(description) <> '')
);

CREATE INDEX idx_complaints_status_created ON complaints (status, created_at DESC);
CREATE INDEX idx_complaints_shop ON complaints (shop_id);

CREATE TRIGGER trg_complaints_updated_at
    BEFORE UPDATE ON complaints
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

-- -----------------------------------------------------------------------------
-- notifications (in-app notification feed)
-- -----------------------------------------------------------------------------
CREATE TABLE notifications (
    id              UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID            NOT NULL,
    type            VARCHAR(40)     NOT NULL,
    title           VARCHAR(140)    NOT NULL,
    message         TEXT            NOT NULL,
    reference_type  VARCHAR(40),
    reference_id    UUID,
    is_read         BOOLEAN         NOT NULL DEFAULT FALSE,
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_notifications_type CHECK (
        type IN (
            'BOOKING_CONFIRMED',
            'BOOKING_CANCELLED',
            'BOOKING_RESCHEDULED',
            'BOOKING_COMPLETED',
            'BOOKING_NO_SHOW',
            'BOOKING_REMINDER',
            'SHOP_APPROVED',
            'SHOP_REJECTED',
            'REVIEW_RECEIVED',
            'COMPLAINT_UPDATED',
            'SYSTEM'
        )
    ),
    CONSTRAINT chk_notifications_ref_type CHECK (
        reference_type IS NULL OR reference_type IN ('APPOINTMENT', 'SHOP', 'REVIEW', 'COMPLAINT')
    )
);

CREATE INDEX idx_notifications_user_unread
    ON notifications (user_id, is_read, created_at DESC);
CREATE INDEX idx_notifications_user_created
    ON notifications (user_id, created_at DESC);
