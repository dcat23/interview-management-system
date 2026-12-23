package xyz.catuns.imp.api.oauth;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.converter.OAuth2ClientRegistrationRegisteredClientConverter;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

import java.util.List;

/**
 * Turns a dynamic registration (RFC 7591) into a client IMS accepts, whatever it asked for:
 * <ul>
 *   <li>the authorization code grant with PKCE, and refresh tokens; no other grant;</li>
 *   <li>the {@code mcp} scope only;</li>
 *   <li>consent asked of the user the first time;</li>
 *   <li>at least one redirect URI, each HTTPS or loopback HTTP ({@link RedirectUris}).</li>
 * </ul>
 * The registration response reports what was granted, so a client sees the result. Its
 * authentication method is the one it asked for: {@code none} (a public client), or a client
 * secret, which this server generates and returns once.
 */
final class McpClientRegistrationConverter implements Converter<OAuth2ClientRegistration, RegisteredClient> {

    private final Converter<OAuth2ClientRegistration, RegisteredClient> delegate =
            new OAuth2ClientRegistrationRegisteredClientConverter();
    private final TokenSettings tokenSettings;

    McpClientRegistrationConverter(TokenSettings tokenSettings) {
        this.tokenSettings = tokenSettings;
    }

    @Override
    public RegisteredClient convert(OAuth2ClientRegistration registration) {
        List<String> redirectUris = registration.getRedirectUris();
        if (redirectUris == null || redirectUris.isEmpty()) {
            throw invalidRedirectUri("A redirect_uri is required");
        }
        String invalid = RedirectUris.firstInvalid(redirectUris);
        if (invalid != null) {
            throw invalidRedirectUri("Redirect URIs must be HTTPS, or HTTP to localhost: " + invalid);
        }
        RegisteredClient client = delegate.convert(registration);
        return McpClients.restrict(RegisteredClient.from(client), tokenSettings).build();
    }

    private static OAuth2AuthenticationException invalidRedirectUri(String description) {
        return new OAuth2AuthenticationException(new OAuth2Error("invalid_redirect_uri", description, null));
    }
}
