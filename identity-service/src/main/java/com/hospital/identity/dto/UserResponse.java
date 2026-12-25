package com.hospital.identity.dto;

import com.hospital.identity.entity.Role;
import com.hospital.identity.entity.User;
import com.hospital.identity.entity.UserStatus;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, String fullName, Role role, UserStatus status, Instant createdAt) {
    public static UserResponse of(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getStatus(), u.getCreatedAt());
    }
}
