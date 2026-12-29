-- =============================================================================
-- V3: Shop Services, Employees & Employee-Service Assignments
-- Includes composite UNIQUE (id, shop_id) keys for DB-enforced tenant isolation.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- shop_services
-- -----------------------------------------------------------------------------
CREATE TABLE shop_services (
    id                  UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id             UUID            NOT NULL,
    name                VARCHAR(120)    NOT NULL,
    description         TEXT,
    price               NUMERIC(12, 2)  NOT NULL,
    duration_minutes    INT             NOT NULL,
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_shop_services_id_shop UNIQUE (id, shop_id),
    CONSTRAINT fk_shop_services_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    CONSTRAINT chk_shop_services_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_shop_services_price CHECK (price >= 0.00),
    CONSTRAINT chk_shop_services_duration CHECK (duration_minutes BETWEEN 5 AND 480)
);

CREATE INDEX idx_shop_services_shop_active ON shop_services (shop_id, is_active);
CREATE INDEX idx_shop_services_price_active ON shop_services (price)
    WHERE is_active = TRUE;
CREATE INDEX idx_shop_services_name_trgm ON shop_services USING GIN (name gin_trgm_ops);

CREATE TRIGGER trg_shop_services_updated_at
    BEFORE UPDATE ON shop_services
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

-- -----------------------------------------------------------------------------
-- employees
-- -----------------------------------------------------------------------------
CREATE TABLE employees (
    id          UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id     UUID            NOT NULL,
    full_name   VARCHAR(120)    NOT NULL,
    title       VARCHAR(80),
    phone       VARCHAR(20),
    email       VARCHAR(255),
    avatar_url  VARCHAR(512),
    is_active   BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_employees_id_shop UNIQUE (id, shop_id),
    CONSTRAINT fk_employees_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    CONSTRAINT chk_employees_name_not_blank CHECK (btrim(full_name) <> '')
);

CREATE INDEX idx_employees_shop_active ON employees (shop_id, is_active);

CREATE TRIGGER trg_employees_updated_at
    BEFORE UPDATE ON employees
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

-- -----------------------------------------------------------------------------
-- employee_services (same-shop integrity enforced via composite FKs)
-- -----------------------------------------------------------------------------
CREATE TABLE employee_services (
    employee_id     UUID        NOT NULL,
    service_id      UUID        NOT NULL,
    shop_id         UUID        NOT NULL,
    is_available    BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_employee_services PRIMARY KEY (employee_id, service_id),
    CONSTRAINT fk_employee_services_employee FOREIGN KEY (employee_id, shop_id)
        REFERENCES employees (id, shop_id) ON DELETE CASCADE,
    CONSTRAINT fk_employee_services_service FOREIGN KEY (service_id, shop_id)
        REFERENCES shop_services (id, shop_id) ON DELETE CASCADE
);

CREATE INDEX idx_employee_services_lookup ON employee_services (shop_id, service_id, is_available);
