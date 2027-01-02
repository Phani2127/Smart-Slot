package com.smartslot.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Records immutable security & moderation audit events into PostgreSQL {@code audit_logs}.
 * Failures are logged without rolling back the caller's business transaction.
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);
    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(UserPrincipal actor, String action, String targetType, UUID targetId, String summary) {
        record(actor != null ? actor.getId() : null,
                actor != null && actor.getRole() != null ? actor.getRole().name() : "SYSTEM",
                action, targetType, targetId, summary, null);
    }

    @Transactional
    public void record(UUID actorUserId, String actorRole, String action,
                       String targetType, UUID targetId, String summary, String ipAddress) {
        try {
            String safeSummary = summary != null && summary.length() > 500
                    ? summary.substring(0, 500)
                    : summary;
            auditLogRepository.save(new AuditLog(
                    actorUserId, actorRole, action, targetType, targetId, safeSummary, ipAddress
            ));
        } catch (Exception ex) {
            log.warn("Could not write audit log {}: {}", action, ex.getMessage());
        }
    }
}
