package xyz.catuns.imp.api.oauth.dto;

import java.util.List;

/**
 * What the consent page shows about a client asking for access: its name (chosen by the client
 * when it registered itself, so not proof of who it is), where it sends the user back to, and
 * whether a user created it in Settings.
 */
public record OAuthAppResponse(
        String clientId,
        String name,
        List<String> redirectHosts,
        boolean preRegistered
) {
}
