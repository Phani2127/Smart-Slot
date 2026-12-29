-- Singleton table storing platform-wide administrator preferences.
CREATE TABLE platform_settings (
    id                   SMALLINT    PRIMARY KEY CHECK (id = 1),
    ai_dashboard_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    updated_by           UUID        REFERENCES users(id) ON DELETE SET NULL,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO platform_settings (id, ai_dashboard_enabled)
VALUES (1, TRUE)
ON CONFLICT (id) DO NOTHING;
