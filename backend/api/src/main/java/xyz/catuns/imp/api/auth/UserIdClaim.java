package xyz.catuns.imp.api.auth;

import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.spring.jwt.core.token.JwtClaimsCustomizer;
import xyz.catuns.spring.jwt.core.token.TokenRequest;

/**
 * Adds the user's ID as {@code uid} to every user token. {@code sub} stays the email, which IMS
 * code reads as the authentication name; services that need a stable user ID (the question bank
 * records it as the author) read {@code uid}.
 * <p>
 * The ID comes from the signed-in {@link User} (password sign-in, API keys), or from the
 * {@code uid} of the JWT the caller presented (an MCP access token, when IMS signs a question
 * bank token for that caller).
 */
public class UserIdClaim implements JwtClaimsCustomizer {

    public static final String CLAIM = "uid";

    @Override
    public void customize(JwtClaimsSet.Builder claims, TokenRequest request) {
        if (request.authentication() == null) {
            return;
        }
        if (request.authentication().getPrincipal() instanceof User user && user.getId() != null) {
            claims.claim(CLAIM, user.getId().toString());
        } else if (request.authentication() instanceof JwtAuthenticationToken jwt
                && jwt.getToken().hasClaim(CLAIM)) {
            claims.claim(CLAIM, jwt.getToken().getClaimAsString(CLAIM));
        }
    }
}
