package xyz.catuns.imp.api.user.dto;

import jakarta.validation.constraints.Email;
import xyz.catuns.imp.api.user.entity.UserRole;

import java.util.Set;

public record UpdateUserRequest(
        String name,
        @Email String email,
        Set<UserRole> roles,
        Boolean active
) {
}
