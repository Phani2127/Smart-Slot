-- Customers can save favourite shops (salons, spas, clinics, etc.) for quick access
CREATE TABLE IF NOT EXISTS favourite_shops (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    shop_id     UUID NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_favourite_customer_shop UNIQUE (customer_id, shop_id)
);

CREATE INDEX IF NOT EXISTS idx_favourite_shops_customer_created
    ON favourite_shops (customer_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_favourite_shops_shop
    ON favourite_shops (shop_id);
