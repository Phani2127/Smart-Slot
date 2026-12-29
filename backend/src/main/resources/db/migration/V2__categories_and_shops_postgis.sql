-- =============================================================================
-- V2: Categories, Shops (PostGIS GEOGRAPHY POINT SRID 4326) & Shop Images
-- =============================================================================

-- -----------------------------------------------------------------------------
-- categories
-- -----------------------------------------------------------------------------
CREATE TABLE categories (
    id          UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(80)     NOT NULL,
    slug        VARCHAR(100)    NOT NULL,
    description TEXT,
    icon_url    VARCHAR(512),
    is_active   BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_categories_name UNIQUE (name),
    CONSTRAINT uq_categories_slug UNIQUE (slug),
    CONSTRAINT chk_categories_slug_lower CHECK (slug = lower(btrim(slug)))
);

CREATE INDEX idx_categories_active ON categories (is_active, name);

CREATE TRIGGER trg_categories_updated_at
    BEFORE UPDATE ON categories
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

-- -----------------------------------------------------------------------------
-- shops
-- -----------------------------------------------------------------------------
CREATE TABLE shops (
    id                          UUID                    PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id                    UUID                    NOT NULL,
    category_id                 UUID                    NOT NULL,
    name                        VARCHAR(150)            NOT NULL,
    description                 TEXT,
    phone                       VARCHAR(20),
    address_line                VARCHAR(255)            NOT NULL,
    area                        VARCHAR(120)            NOT NULL,
    city                        VARCHAR(100)            NOT NULL,
    state                       VARCHAR(100)            NOT NULL,
    postal_code                 VARCHAR(20)             NOT NULL,
    country                     VARCHAR(80)             NOT NULL DEFAULT 'India',
    latitude                    NUMERIC(9, 6)           NOT NULL,
    longitude                   NUMERIC(9, 6)           NOT NULL,
    location                    GEOGRAPHY(POINT, 4326)  NOT NULL,
    timezone                    VARCHAR(64)             NOT NULL DEFAULT 'Asia/Kolkata',
    slot_interval_minutes       INT                     NOT NULL DEFAULT 15,
    min_booking_lead_minutes    INT                     NOT NULL DEFAULT 15,
    max_advance_booking_days    INT                     NOT NULL DEFAULT 30,
    cancellation_cutoff_minutes INT                     NOT NULL DEFAULT 120,
    approval_status             VARCHAR(20)             NOT NULL DEFAULT 'PENDING',
    rejection_reason            TEXT,
    approved_by                 UUID,
    approved_at                 TIMESTAMPTZ,
    is_active                   BOOLEAN                 NOT NULL DEFAULT TRUE,
    avg_rating                  NUMERIC(3, 2)           NOT NULL DEFAULT 0.00,
    review_count                INT                     NOT NULL DEFAULT 0,
    created_at                  TIMESTAMPTZ             NOT NULL DEFAULT now(),
    updated_at                  TIMESTAMPTZ             NOT NULL DEFAULT now(),

    CONSTRAINT fk_shops_owner FOREIGN KEY (owner_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_shops_category FOREIGN KEY (category_id)
        REFERENCES categories (id) ON DELETE RESTRICT,
    CONSTRAINT fk_shops_approved_by FOREIGN KEY (approved_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_shops_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_shops_lat_range CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_shops_lng_range CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_shops_slot_interval CHECK (slot_interval_minutes IN (5, 10, 15, 20, 30, 60)),
    CONSTRAINT chk_shops_min_lead CHECK (min_booking_lead_minutes >= 0),
    CONSTRAINT chk_shops_max_advance CHECK (max_advance_booking_days BETWEEN 1 AND 365),
    CONSTRAINT chk_shops_cancel_cutoff CHECK (cancellation_cutoff_minutes >= 0),
    CONSTRAINT chk_shops_approval_status CHECK (approval_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_shops_avg_rating CHECK (avg_rating BETWEEN 0.00 AND 5.00),
    CONSTRAINT chk_shops_review_count CHECK (review_count >= 0)
);

-- Keep PostGIS geography point synchronized automatically from latitude/longitude
CREATE OR REPLACE FUNCTION fn_sync_shop_location()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.location := ST_SetSRID(
        ST_MakePoint(NEW.longitude::double precision, NEW.latitude::double precision),
        4326
    )::geography;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_shops_sync_location
    BEFORE INSERT OR UPDATE OF latitude, longitude ON shops
    FOR EACH ROW
    EXECUTE FUNCTION fn_sync_shop_location();

CREATE TRIGGER trg_shops_updated_at
    BEFORE UPDATE ON shops
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

-- Spatial & discovery indexes
CREATE INDEX idx_shops_location_gist ON shops USING GIST (location);
CREATE INDEX idx_shops_public_lookup ON shops (approval_status, is_active, category_id);
CREATE INDEX idx_shops_owner ON shops (owner_id);
CREATE INDEX idx_shops_city_area ON shops (lower(city), lower(area));
CREATE INDEX idx_shops_postal_code ON shops (postal_code);
CREATE INDEX idx_shops_name_trgm ON shops USING GIN (name gin_trgm_ops);
CREATE INDEX idx_shops_area_trgm ON shops USING GIN (area gin_trgm_ops);
CREATE INDEX idx_shops_rating_public ON shops (avg_rating DESC, review_count DESC)
    WHERE approval_status = 'APPROVED' AND is_active = TRUE;

-- -----------------------------------------------------------------------------
-- shop_images
-- -----------------------------------------------------------------------------
CREATE TABLE shop_images (
    id          UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id     UUID            NOT NULL,
    image_url   VARCHAR(512)    NOT NULL,
    storage_key VARCHAR(255)    NOT NULL,
    is_primary  BOOLEAN         NOT NULL DEFAULT FALSE,
    sort_order  INT             NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT fk_shop_images_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE CASCADE,
    CONSTRAINT chk_shop_images_sort_order CHECK (sort_order >= 0)
);

-- At most one primary image per shop
CREATE UNIQUE INDEX uq_shop_images_primary ON shop_images (shop_id)
    WHERE is_primary = TRUE;
CREATE INDEX idx_shop_images_shop ON shop_images (shop_id, sort_order);
