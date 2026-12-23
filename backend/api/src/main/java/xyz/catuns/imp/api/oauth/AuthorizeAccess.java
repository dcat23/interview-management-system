package xyz.catuns.imp.api.oauth;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.Set;
import java.util.function.Supplier;

/**
 * Who may approve an MCP client at {@code /oauth2/authorize}: a signed-in admin or supporter,
 * the same people who may create API keys. A pre-registered client is its owner's alone.
 * Someone not signed in is sent to the sign-in page.
 */
final class AuthorizeAccess implements AuthorizationManager<RequestAuthorizationContext> {

    static final Set<String> ALLOWED_ROLES = Set.of("ROLE_ADMIN", "ROLE_SUPPORTER");

    private final OAuthClientOwners owners;

    AuthorizeAccess(OAuthClientOwners owners) {
        this.owners = owners;
    }

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> authentication,
                                         RequestAuthorizationContext context) {
        Authentication user = authentication.get();
        if (user == null || !user.isAuthenticated() || user instanceof AnonymousAuthenticationToken) {
            return new AuthorizationDecision(false);
        }
        if (!mayAuthorize(user)) {
            return new AuthorizationDecision(false);
        }
        String clientId = context.getRequest().getParameter(OAuth2ParameterNames.CLIENT_ID);
        if (clientId != null) {
            boolean ownedByOther = owners.ownerEmailByClientId(clientId)
                    .map(owner -> !owner.equalsIgnoreCase(user.getName()))
                    .orElse(false);
            if (ownedByOther) {
                return new AuthorizationDecision(false);
            }
        }
        return new AuthorizationDecision(true);
    }

    static boolean mayAuthorize(Authentication user) {
        return user.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(ALLOWED_ROLES::contains);
    }
}
