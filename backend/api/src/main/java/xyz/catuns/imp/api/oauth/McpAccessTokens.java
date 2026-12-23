package xyz.catuns.imp.api.oauth;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import xyz.catuns.imp.api.apikey.ApiKeyAuthFilter;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.trust.TrustedIssuer;

import java.util.Collection;
import java.util.List;

/**
 * How IMS accepts the access tokens it issues to MCP clients: a trusted issuer for the jwt
 * starter's chain, next to IMS's own user tokens (issuer {@code ims}). A token is accepted when
 * <ul>
 *   <li>IMS signed it, its issuer is the authorization server and its audience the MCP resource;</li>
 *   <li>its grant is still active: deleting the client, or revoking the token at
 *       {@code /oauth2/revoke}, takes effect at once, not when the token expires.</li>
 * </ul>
 * It grants {@code ROLE_AI_AGENT} only, as an API key does: never the user's own roles.
 */
final class McpAccessTokens {

    private McpAccessTokens() {
    }

    static TrustedIssuer trustedIssuer(OAuthProperties properties, JwtKeys keys,
                                       OAuth2AuthorizationService authorizations) {
        NimbusJwtDecoder decoder = keys.decoder();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                audience(properties.resource()),
                active(authorizations)));
        return new TrustedIssuer(properties.issuer(), decoder, McpAccessTokens::authorities, "sub");
    }

    static Collection<GrantedAuthority> authorities(Jwt jwt) {
        List<String> scopes = jwt.getClaimAsStringList("scope");
        if (scopes == null && jwt.hasClaim("scope")) {
            scopes = List.of(jwt.getClaimAsString("scope").split(" "));
        }
        return scopes != null && scopes.contains(OAuthProperties.MCP_SCOPE)
                ? List.of(new SimpleGrantedAuthority(ApiKeyAuthFilter.AI_AGENT_AUTHORITY))
                : List.of();
    }

    private static OAuth2TokenValidator<Jwt> audience(String resource) {
        OAuth2Error error = new OAuth2Error("invalid_token", "The token is not for this resource", null);
        return jwt -> jwt.getAudience() != null && jwt.getAudience().contains(resource)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(error);
    }

    private static OAuth2TokenValidator<Jwt> active(OAuth2AuthorizationService authorizations) {
        OAuth2Error error = new OAuth2Error("invalid_token", "The token has been revoked", null);
        return jwt -> {
            OAuth2Authorization authorization = authorizations.findByToken(jwt.getTokenValue(), OAuth2TokenType.ACCESS_TOKEN);
            boolean active = authorization != null && authorization.getAccessToken() != null
                    && authorization.getAccessToken().isActive();
            return active ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(error);
        };
    }
}
