-- =============================================================================
-- V16: Permanent employee portal links, OTP verification, and scoped sessions
-- =============================================================================

ALTER TABLE employees
    ADD COLUMN portal_token VARCHAR(64);

UPDATE employees
SET portal_token = replace(gen_random_uuid()::text, '-', '')
WHERE portal_token IS NULL;

ALTER TABLE employees
    ALTER COLUMN portal_token SET NOT NULL;

ALTER TABLE employees
    ADD CONSTRAINT uq_employees_portal_token UNIQUE (portal_token);

CREATE TABLE employee_otps (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID        NOT NULL REFERENCES employees(id) ON DELETE CASCADE,
    code_hash   VARCHAR(128) NOT NULL,
    attempts    SMALLINT    NOT NULL DEFAULT 0,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_employee_otps_employee_active
    ON employee_otps (employee_id, created_at DESC)
    WHERE used_at IS NULL;

CREATE TABLE employee_sessions (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID        NOT NULL REFERENCES employees(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_employee_sessions_employee
    ON employee_sessions (employee_id)
    WHERE revoked_at IS NULL;
