-- V20: Email verification OTPs and forgot-password 6-digit OTP support
-- Existing/seeded users default to email_verified = TRUE so no real or local accounts are locked out.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS email_verification_otps (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code_hash  VARCHAR(128) NOT NULL,
    attempts   INT          NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ  NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_email_verification_otps_user_created
    ON email_verification_otps (user_id, created_at DESC);

ALTER TABLE password_reset_tokens
    ADD COLUMN IF NOT EXISTS otp_code_hash VARCHAR(128);

ALTER TABLE password_reset_tokens
    ADD COLUMN IF NOT EXISTS otp_attempts INT NOT NULL DEFAULT 0;
