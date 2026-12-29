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
        Instant createdAt
) {
}
