package xyz.catuns.imp.api.client.dto;

import xyz.catuns.imp.api.client.entity.NameMatchMode;

import java.time.Instant;
import java.util.UUID;

public record ClientResponse(
        UUID id,
        String name,
        String industry,
        NameMatchMode nameMatchMode,
        boolean active,
        Instant createdAt
) {
}
