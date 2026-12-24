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
 * @param webUrl             the IMS web app's URL. Its pages sign the user in and ask for consent
 *                           ({@code /oauth/continue}, {@code /oauth/consent}); it must share
 *                           IMS's site (same registrable domain), so the browser keeps sending
 *                           IMS's session cookie between them
 * @param accessTokenTtl     how long an access token lasts; a client refreshes it after
 * @param refreshTokenTtl    how long a refresh token lasts. Each use issues a new one, so an agent
 *                           used at least this often stays connected
 * @param openRegistration   let clients register themselves (RFC 7591), with no initial token.
 *                           Claude and ChatGPT do. Pre-registered clients work either way
 */
@ConfigurationProperties(prefix = "ims.oauth")
public record OAuthProperties(
        @DefaultValue("http://localhost:8080") String issuer,
        @DefaultValue("http://localhost:4200") String webUrl,
        @DefaultValue("PT1H") Duration accessTokenTtl,
        @DefaultValue("P30D") Duration refreshTokenTtl,
        @DefaultValue("true") boolean openRegistration
) {

    /** The only scope: act as the signed-in user's AI agent, with ROLE_AI_AGENT. */
    public static final String MCP_SCOPE = "mcp";

    public OAuthProperties {
        issuer = trimSlash(issuer);
        webUrl = trimSlash(webUrl);
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** The web app page that signs the user in and hands the sign-in back (OAuthHandoffs). */
    public String continuePage() {
        return webUrl + "/oauth/continue";
    }

    /** The web app page that asks the user to approve a client. */
    public String consentPage() {
        return webUrl + "/oauth/consent";
    }

    /** The MCP resource: an access token's audience. */
    public String resource() {
        return issuer;
    }
}
