package com.smartslot.security;

import com.smartslot.exception.ForbiddenException;
import com.smartslot.user.entity.Role;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Reusable resource-ownership guard used across shops, services, employees, and appointments.
 * Prevents horizontal privilege escalation by never trusting frontend-supplied owner/user IDs.
 */
@Component
public class OwnershipValidator {

    public void requireOwnerOrAdmin(UserPrincipal actor, UUID resourceOwnerId, String resourceLabel) {
        if (actor == null) {
            throw new ForbiddenException("Authentication required");
        }
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (resourceOwnerId == null || !resourceOwnerId.equals(actor.getId())) {
            throw new ForbiddenException("You do not have permission to access this " + resourceLabel);
        }
    }
}
