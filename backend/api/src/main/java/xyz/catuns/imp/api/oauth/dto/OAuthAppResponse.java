package xyz.catuns.imp.api.oauth.dto;

import java.util.List;

/**
 * What the consent page shows about a client asking for access: its name (chosen by the client
 * when it registered itself, so not proof of who it is), where it sends the user back to, and
 * whether a user created it in Settings. {@code authorizeUrl} is where the consent forms post:
 * {@code /oauth2/authorize} on IMS's public URL, the host holding the browser's OAuth session.
 */
public record OAuthAppResponse(
        String clientId,
        String name,
        List<String> redirectHosts,
        boolean preRegistered,
        String authorizeUrl
) {
}
