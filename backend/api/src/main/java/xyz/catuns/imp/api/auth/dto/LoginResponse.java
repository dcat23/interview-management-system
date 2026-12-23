package xyz.catuns.imp.api.auth.dto;

import java.util.List;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        List<String> roles,
        long expiration
) {
}
