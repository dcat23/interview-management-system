package xyz.catuns.imp.api.questionbank;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import xyz.catuns.spring.jwt.core.token.TokenIssuer;
import xyz.catuns.spring.jwt.core.token.TokenRequest;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Calls the bank as the signed-in caller, so the bank's audit names the person.
 * <ul>
 *   <li>A user signed in with an IMS token: that token is relayed as it is.</li>
 *   <li>Any other authenticated caller (an AI agent's API key): IMS signs a short-lived token
 *       for it, with audience {@value #AUDIENCE}, the caller's name as {@code sub}, its roles,
 *       and the owner's user ID as {@code uid}. The API-key bearer token itself is never sent:
 *       the bank refuses it.</li>
 *   <li>No caller: the call is refused before it is sent. Background work would need a
 *       service-token registration and its own bank role mapping (none planned).</li>
 * </ul>
 * The jwt starter's TOKEN_RELAY registration is not used: it relays an OAuth2 login session's
 * token, and IMS has its own login, not an OAuth2 client one.
 */
public class BankTokenInterceptor implements ClientHttpRequestInterceptor {

    public static final String AUDIENCE = "question-bank";
    static final Duration MINTED_LIFETIME = Duration.ofMinutes(5);

    private final TokenIssuer tokenIssuer;
    private final String userTokenIssuer;

    /**
     * @param userTokenIssuer the issuer of IMS's own user tokens ({@code jwt.issuer}): only those
     *                        are relayed. Other JWTs IMS accepts, its MCP access tokens, are for
     *                        IMS alone, so the bank gets a minted token for the same user instead.
     */
    public BankTokenInterceptor(TokenIssuer tokenIssuer, String userTokenIssuer) {
        this.tokenIssuer = tokenIssuer;
        this.userTokenIssuer = userTokenIssuer;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        request.getHeaders().setBearerAuth(token(SecurityContextHolder.getContext().getAuthentication()));
        return execution.execute(request, body);
    }

    private String token(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwt
                && userTokenIssuer.equals(jwt.getToken().getClaimAsString("iss"))) {
            return jwt.getToken().getTokenValue();
        }
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new IllegalStateException("No signed-in caller to call the question bank for");
        }
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .collect(Collectors.toSet());
        TokenRequest tokenRequest = new TokenRequest(authentication.getName(), roles, List.of(AUDIENCE), authentication);
        return tokenIssuer.issue(tokenRequest, claims -> claims.expiresAt(Instant.now().plus(MINTED_LIFETIME))).value();
    }
}
