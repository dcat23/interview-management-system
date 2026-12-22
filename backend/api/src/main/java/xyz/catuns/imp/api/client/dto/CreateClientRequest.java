package xyz.catuns.imp.api.client.dto;

import jakarta.validation.constraints.NotBlank;
import xyz.catuns.imp.api.client.entity.NameMatchMode;

public record CreateClientRequest(
        @NotBlank String name,
        String industry,
        /** Admins only; {@code BLOCK} when omitted. */
        NameMatchMode nameMatchMode
) {
}
