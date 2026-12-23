package xyz.catuns.imp.api.auth.dto;

import java.time.Instant;
import java.util.UUID;

import java.util.List;

public record MeResponse(
        UUID id,
        String name,
        String email,
        List<String> roles,
        boolean active,
        Instant createdAt
) {
}
