package xyz.catuns.imp.api.user.dto;

import xyz.catuns.imp.api.user.entity.UserRole;

import java.time.Instant;
import java.util.UUID;

import java.util.List;

public record UserResponse(
        UUID id,
        String name,
        String email,
        List<UserRole> roles,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
