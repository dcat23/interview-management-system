package xyz.catuns.imp.api.oauth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * IMS as an OAuth 2.1 authorization server for MCP clients.
 *
 * @param issuer             IMS's public URL. It is the authorization server's issuer, the MCP
 *                           resource the access tokens are for (their {@code aud}), and the base
 *                           of every endpoint the metadata advertises
 * @param accessTokenTtl     how long an access token lasts; a client refreshes it after
 * @param refreshTokenTtl    how long a refresh token lasts. Each use issues a new one, so an agent
 *                           used at least this often stays connected
 * @param openRegistration   let clients register themselves (RFC 7591), with no initial token.
 *                           Claude and ChatGPT do. Pre-registered clients work either way
 */
@ConfigurationProperties(prefix = "ims.oauth")
public record OAuthProperties(
        @DefaultValue("http://localhost:8080") String issuer,
        @DefaultValue("PT1H") Duration accessTokenTtl,
        @DefaultValue("P30D") Duration refreshTokenTtl,
        @DefaultValue("true") boolean openRegistration
) {

    /** The only scope: act as the signed-in user's AI agent, with ROLE_AI_AGENT. */
    public static final String MCP_SCOPE = "mcp";

    public OAuthProperties {
        issuer = issuer.endsWith("/") ? issuer.substring(0, issuer.length() - 1) : issuer;
    }

    /** The MCP resource: an access token's audience. */
    public String resource() {
        return issuer;
    }
}
