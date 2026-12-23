package xyz.catuns.imp.api.oauth;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import xyz.catuns.imp.api.auth.UserIdClaim;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.repository.UserRepository;

import java.util.Collections;

/**
 * The claims of an MCP access token (RFC 9068 shape): {@code sub} the user's email, as on IMS's
 * own user tokens; {@code uid} their user ID, so calls relayed to the question bank carry it;
 * {@code aud} the MCP resource, not the client, so the token is good here and nowhere else;
 * {@code client_id}; and {@code scope}.
 * <p>
 * The user is read again on every issue, a refresh included: a user deactivated, or no longer an
 * admin or supporter, gets no new token.
 */
final class McpAccessTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext> {

    private final UserRepository users;
    private final String resource;

    McpAccessTokenCustomizer(UserRepository users, String resource) {
        this.users = users;
        this.resource = resource;
    }

    @Override
    public void customize(JwtEncodingContext context) {
        if (!OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
            return;
        }
        String email = context.getPrincipal().getName();
        User user = users.findByEmail(email)
                .filter(User::isEnabled)
                .filter(found -> found.getAuthorities().stream()
                        .anyMatch(authority -> AuthorizeAccess.ALLOWED_ROLES.contains(authority.getAuthority())))
                .orElseThrow(() -> new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.INVALID_GRANT,
                        "The user can no longer authorize AI agents", null)));
        // Stored with the grant as JSON: a list type on Spring Security's Jackson allowlist, not List.of's.
        context.getClaims()
                .audience(Collections.singletonList(resource))
                .claim(UserIdClaim.CLAIM, user.getId().toString())
                .claim("client_id", context.getRegisteredClient().getClientId());
    }
}
