package xyz.catuns.imp.api.oauth.dto;

import java.time.Instant;
import java.util.List;

/**
 * An app the caller has connected: a client holding a live grant for them.
 * {@code lastTokenAt} is when it last got an access token (sign-in or refresh).
 */
public record OAuthConnectionResponse(
        String clientId,
        String name,
        List<String> scopes,
        boolean preRegistered,
        Instant connectedAt,
        Instant lastTokenAt
) {
}
