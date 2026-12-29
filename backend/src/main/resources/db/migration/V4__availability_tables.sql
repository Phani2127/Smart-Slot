-- =============================================================================
-- V4: Availability Configuration Tables
-- day_of_week follows ISO-8601: 1 = Monday .. 7 = Sunday
-- =============================================================================

-- -----------------------------------------------------------------------------
-- shop_working_hours
-- -----------------------------------------------------------------------------
CREATE TABLE shop_working_hours (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id     UUID        NOT NULL,
    day_of_week SMALLINT    NOT NULL,
    open_time   TIME,
    close_time  TIME,
    is_closed   BOOLEAN     NOT NULL DEFAULT FALSE,

    CONSTRAINT uq_shop_working_hours_day UNIQUE (shop_id, day_of_week),
    CONSTRAINT fk_shop_working_hours_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    CONSTRAINT chk_shop_working_hours_dow CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_shop_working_hours_times CHECK (
        (is_closed = TRUE AND open_time IS NULL AND close_time IS NULL)
        OR
        (is_closed = FALSE AND open_time IS NOT NULL AND close_time IS NOT NULL AND close_time > open_time)
    )
);

-- -----------------------------------------------------------------------------
-- shop_breaks (recurring weekly shop-wide breaks)
-- -----------------------------------------------------------------------------
CREATE TABLE shop_breaks (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id     UUID        NOT NULL,
    day_of_week SMALLINT    NOT NULL,
    start_time  TIME        NOT NULL,
    end_time    TIME        NOT NULL,
    label       VARCHAR(80),

    CONSTRAINT fk_shop_breaks_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    CONSTRAINT chk_shop_breaks_dow CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_shop_breaks_range CHECK (end_time > start_time)
);

CREATE INDEX idx_shop_breaks_lookup ON shop_breaks (shop_id, day_of_week);

-- -----------------------------------------------------------------------------
-- employee_working_hours
-- -----------------------------------------------------------------------------
CREATE TABLE employee_working_hours (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID        NOT NULL,
    day_of_week SMALLINT    NOT NULL,
    start_time  TIME,
    end_time    TIME,
    is_working  BOOLEAN     NOT NULL DEFAULT TRUE,

    CONSTRAINT uq_employee_working_hours_day UNIQUE (employee_id, day_of_week),
    CONSTRAINT fk_employee_working_hours_employee FOREIGN KEY (employee_id)
        REFERENCES employees (id) ON DELETE CASCADE,
    CONSTRAINT chk_employee_working_hours_dow CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_employee_working_hours_times CHECK (
        (is_working = FALSE AND start_time IS NULL AND end_time IS NULL)
        OR
        (is_working = TRUE AND start_time IS NOT NULL AND end_time IS NOT NULL AND end_time > start_time)
    )
);

-- -----------------------------------------------------------------------------
-- employee_breaks (recurring weekly breaks per employee)
-- -----------------------------------------------------------------------------
CREATE TABLE employee_breaks (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID        NOT NULL,
    day_of_week SMALLINT    NOT NULL,
    start_time  TIME        NOT NULL,
    end_time    TIME        NOT NULL,
    label       VARCHAR(80),

    CONSTRAINT fk_employee_breaks_employee FOREIGN KEY (employee_id)
        REFERENCES employees (id) ON DELETE CASCADE,
    CONSTRAINT chk_employee_breaks_dow CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_employee_breaks_range CHECK (end_time > start_time)
);

CREATE INDEX idx_employee_breaks_lookup ON employee_breaks (employee_id, day_of_week);

-- -----------------------------------------------------------------------------
-- shop_holidays
-- -----------------------------------------------------------------------------
CREATE TABLE shop_holidays (
    id                  UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id             UUID            NOT NULL,
    holiday_date        DATE            NOT NULL,
    reason              VARCHAR(150),
    is_recurring_yearly BOOLEAN         NOT NULL DEFAULT FALSE,

    CONSTRAINT uq_shop_holidays_date UNIQUE (shop_id, holiday_date),
    CONSTRAINT fk_shop_holidays_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE
);

CREATE INDEX idx_shop_holidays_recurring ON shop_holidays (
    shop_id,
    (EXTRACT(MONTH FROM holiday_date)),
    (EXTRACT(DAY FROM holiday_date))
) WHERE is_recurring_yearly = TRUE;

-- -----------------------------------------------------------------------------
-- employee_holidays
-- -----------------------------------------------------------------------------
CREATE TABLE employee_holidays (
    id              UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id     UUID            NOT NULL,
    holiday_date    DATE            NOT NULL,
    reason          VARCHAR(150),

    CONSTRAINT uq_employee_holidays_date UNIQUE (employee_id, holiday_date),
    CONSTRAINT fk_employee_holidays_employee FOREIGN KEY (employee_id)
        REFERENCES employees (id) ON DELETE CASCADE
);

-- -----------------------------------------------------------------------------
-- blocked_times (one-off shop-wide or employee-specific UTC datetime blocks)
-- employee_id NULL => applies to entire shop
-- -----------------------------------------------------------------------------
CREATE TABLE blocked_times (
    id          UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id     UUID            NOT NULL,
    employee_id UUID,
    start_time  TIMESTAMPTZ     NOT NULL,
    end_time    TIMESTAMPTZ     NOT NULL,
    reason      VARCHAR(200),
    created_by  UUID            NOT NULL,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT fk_blocked_times_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    -- MATCH SIMPLE skips FK when employee_id IS NULL; enforces same-shop when set
    CONSTRAINT fk_blocked_times_employee_shop FOREIGN KEY (employee_id, shop_id)
        REFERENCES employees (id, shop_id) ON DELETE CASCADE,
    CONSTRAINT fk_blocked_times_created_by FOREIGN KEY (created_by)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_blocked_times_range CHECK (end_time > start_time)
);

CREATE INDEX idx_blocked_times_shop_range
    ON blocked_times USING GIST (shop_id, tstzrange(start_time, end_time, '[)'));
CREATE INDEX idx_blocked_times_emp_range
    ON blocked_times USING GIST (employee_id, tstzrange(start_time, end_time, '[)'))
    WHERE employee_id IS NOT NULL;
