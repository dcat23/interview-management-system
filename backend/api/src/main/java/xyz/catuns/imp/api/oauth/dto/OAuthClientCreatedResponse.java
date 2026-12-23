package xyz.catuns.imp.api.oauth.dto;

import java.time.Instant;
import java.util.List;

/**
 * A new pre-registered client. {@code clientSecret} is in this response only: IMS keeps a hash.
 * {@code authorizationServer} is the issuer a connector may ask for; most find it on their own
 * from the MCP server URL.
 */
public record OAuthClientCreatedResponse(
        String id,
        String name,
        String clientId,
        String clientSecret,
        List<String> redirectUris,
        String authorizationServer,
        Instant createdAt
) {
}
