package xyz.catuns.imp.api.oauth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A pre-registered OAuth client for an MCP connector that asks for a client ID and secret.
 *
 * @param name         shown on the consent page and in Settings
 * @param redirectUris the connector's callback URLs, exactly as it sends them: HTTPS, or HTTP to
 *                     localhost
 */
public record CreateOAuthClientRequest(
        @NotBlank @Size(max = 100) String name,
        @NotEmpty @Size(max = 5) List<@NotBlank @Size(max = 190) String> redirectUris
) {
}
