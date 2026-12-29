package com.smartslot.user.service;

import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.user.dto.UpdateProfileRequest;
import com.smartslot.user.dto.UserResponse;
import com.smartslot.user.entity.User;
import com.smartslot.user.mapper.UserMapper;
import com.smartslot.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID userId) {
        return UserMapper.toResponse(findByIdOrThrow(userId));
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = findByIdOrThrow(userId);
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() == null || request.phone().isBlank() ? null : request.phone().trim());
        return UserMapper.toResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public User findByIdOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
