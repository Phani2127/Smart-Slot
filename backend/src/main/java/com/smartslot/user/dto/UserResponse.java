package com.smartslot.user.dto;

import com.smartslot.user.entity.Role;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        Role role,
        boolean blocked,
        boolean active,
        boolean emailVerified,
        Instant createdAt
) {
    /** Backwards-compatible constructor for existing callers/tests. */
    public UserResponse(UUID id,
                        String email,
                        String fullName,
                        String phone,
                        Role role,
                        boolean blocked,
                        boolean active,
                        Instant createdAt) {
        this(id, email, fullName, phone, role, blocked, active, true, createdAt);
    }
}
