-- Add device/session metadata to refresh_tokens so users can see where their account is logged in.
ALTER TABLE refresh_tokens
    ADD COLUMN device_label VARCHAR(120),
    ADD COLUMN user_agent   VARCHAR(512),
    ADD COLUMN ip_address   VARCHAR(64),
    ADD COLUMN last_used_at TIMESTAMPTZ;

UPDATE refresh_tokens
SET last_used_at = created_at
WHERE last_used_at IS NULL;
