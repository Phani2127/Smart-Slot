package com.smartslot.user.mapper;

import com.smartslot.user.dto.UserResponse;
import com.smartslot.user.entity.User;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getRole(),
                user.isBlocked(),
                user.isActive(),
                user.isEmailVerified(),
                user.getCreatedAt()
        );
    }
}
