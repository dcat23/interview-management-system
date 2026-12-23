package xyz.catuns.imp.api.oauth.dto;

import java.time.Instant;
import java.util.List;

/** A pre-registered OAuth client, without its secret. {@code id} is what DELETE takes. */
public record OAuthClientResponse(
        String id,
        String name,
        String clientId,
        List<String> redirectUris,
        Instant createdAt
) {
}
