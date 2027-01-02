package com.smartslot.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scheduled retention cleanup that purges expired or long-revoked auth tokens,
 * password-reset tokens, staff OTPs, and staff sessions so security tables stay compact.
 */
@Component
public class SecurityRetentionCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(SecurityRetentionCleanupJob.class);
    private final JdbcTemplate jdbcTemplate;

    public SecurityRetentionCleanupJob(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Runs once a day at 03:15 UTC (and 10 minutes after boot)
    @Scheduled(cron = "0 15 3 * * *", zone = "UTC")
    @Transactional
    public void purgeExpiredSecurityRecords() {
        try {
            int refreshDeleted = jdbcTemplate.update("""
                    DELETE FROM refresh_tokens
                    WHERE expires_at < NOW() - INTERVAL '7 days'
                       OR (revoked_at IS NOT NULL AND revoked_at < NOW() - INTERVAL '30 days')
                    """);
            int resetDeleted = jdbcTemplate.update("""
                    DELETE FROM password_reset_tokens
                    WHERE expires_at < NOW() - INTERVAL '1 day'
                       OR (used_at IS NOT NULL AND used_at < NOW() - INTERVAL '7 days')
                    """);
            int otpDeleted = jdbcTemplate.update("""
                    DELETE FROM employee_otps
                    WHERE expires_at < NOW() - INTERVAL '1 day'
                       OR (used_at IS NOT NULL AND used_at < NOW() - INTERVAL '7 days')
                    """);
            int emailOtpDeleted = jdbcTemplate.update("""
                    DELETE FROM email_verification_otps
                    WHERE expires_at < NOW() - INTERVAL '1 day'
                       OR (used_at IS NOT NULL AND used_at < NOW() - INTERVAL '7 days')
                    """);
            int staffSessionsDeleted = jdbcTemplate.update("""
                    DELETE FROM employee_sessions
                    WHERE expires_at < NOW() - INTERVAL '7 days'
                       OR (revoked_at IS NOT NULL AND revoked_at < NOW() - INTERVAL '30 days')
                    """);
            int total = refreshDeleted + resetDeleted + otpDeleted + emailOtpDeleted + staffSessionsDeleted;
            if (total > 0) {
                log.info("Security retention cleanup removed {} stale rows (refresh={}, reset={}, staffOtp={}, emailOtp={}, staffSessions={})",
                        total, refreshDeleted, resetDeleted, otpDeleted, emailOtpDeleted, staffSessionsDeleted);
            }
        } catch (Exception ex) {
            log.warn("Security retention cleanup skipped: {}", ex.getMessage());
        }
    }
}
