package xyz.catuns.imp.api.client.dto;

import xyz.catuns.imp.api.client.entity.NameMatchMode;

public record UpdateClientRequest(
        String name,
        String industry,
        Boolean active,
        /** Admins only. */
        NameMatchMode nameMatchMode
) {
}
