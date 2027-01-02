-- ============================================================
-- V19: Immutable Security Audit Logs for Admin & Owner Actions
-- ============================================================

CREATE TABLE IF NOT EXISTS audit_logs (
    id            UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID            REFERENCES users(id) ON DELETE SET NULL,
    actor_role    VARCHAR(30),
    action        VARCHAR(80)     NOT NULL,
    target_type   VARCHAR(40),
    target_id     UUID,
    summary       VARCHAR(500),
    ip_address    VARCHAR(64),
    created_at    TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_created_at
    ON audit_logs (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_actor
    ON audit_logs (actor_user_id, created_at DESC)
    WHERE actor_user_id IS NOT NULL;
