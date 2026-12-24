package xyz.catuns.imp.api.oauth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** {@code request}: the request ID IMS sent the browser to the web app with. */
public record OAuthHandoffRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9_-]+") String request
) {
}
