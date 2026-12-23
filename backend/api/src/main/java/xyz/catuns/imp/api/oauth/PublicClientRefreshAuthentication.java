package xyz.catuns.imp.api.oauth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.authentication.AuthenticationConverter;

import java.util.HashMap;
import java.util.Map;

/**
 * Lets a public client (no secret, {@code token_endpoint_auth_method: none}) use its refresh
 * token, and revoke its tokens. Spring's own public-client authentication requires a PKCE
 * {@code code_verifier}, which only the authorization code request has, so without this a public
 * client could not refresh, and its user would sign in again every hour, nor revoke on sign-out.
 * OAuth 2.1 allows the refresh when refresh tokens rotate, as IMS's do
 * ({@link McpClients#tokenSettings}); RFC 7009 the revocation. The revocation endpoint still
 * checks that the token was issued to this client.
 */
final class PublicClientRefreshAuthentication {

    private static final String REFRESH_GRANT = AuthorizationGrantType.REFRESH_TOKEN.getValue();
    /** Marks a request this converter took, so the provider handles nothing else. */
    static final String MARKER = PublicClientRefreshAuthentication.class.getName();
    private static final String REVOKE_PATH = "/oauth2/revoke";

    private PublicClientRefreshAuthentication() {
    }

    /**
     * A refresh request at the token endpoint, or a request at the revocation endpoint, carrying
     * only {@code client_id}: no secret, no assertion, no Basic header.
     */
    static final class Converter implements AuthenticationConverter {

        @Override
        public Authentication convert(HttpServletRequest request) {
            boolean refresh = REFRESH_GRANT.equals(request.getParameter(OAuth2ParameterNames.GRANT_TYPE));
            boolean revoke = REVOKE_PATH.equals(request.getRequestURI().substring(request.getContextPath().length()));
            if (!"POST".equals(request.getMethod())
                    || !(refresh || revoke)
                    || request.getHeader(HttpHeaders.AUTHORIZATION) != null
                    || request.getParameter(OAuth2ParameterNames.CLIENT_SECRET) != null
                    || request.getParameter(OAuth2ParameterNames.CLIENT_ASSERTION) != null) {
                return null;
            }
            String[] clientIds = request.getParameterValues(OAuth2ParameterNames.CLIENT_ID);
            if (clientIds == null || clientIds.length != 1 || clientIds[0].isBlank()) {
                return null;
            }
            Map<String, Object> additional = new HashMap<>();
            request.getParameterMap().forEach((name, values) -> {
                if (!OAuth2ParameterNames.CLIENT_ID.equals(name)) {
                    additional.put(name, values.length == 1 ? values[0] : values);
                }
            });
            additional.put(MARKER, true);
            return new OAuth2ClientAuthenticationToken(clientIds[0], ClientAuthenticationMethod.NONE, null, additional);
        }
    }

    /** Authenticates such a request if the client is a registered public client allowed to refresh. */
    static final class Provider implements AuthenticationProvider {

        private final RegisteredClientRepository clients;

        Provider(RegisteredClientRepository clients) {
            this.clients = clients;
        }

        @Override
        public Authentication authenticate(Authentication authentication) {
            OAuth2ClientAuthenticationToken request = (OAuth2ClientAuthenticationToken) authentication;
            if (!ClientAuthenticationMethod.NONE.equals(request.getClientAuthenticationMethod())
                    || !Boolean.TRUE.equals(request.getAdditionalParameters().get(MARKER))) {
                return null;
            }
            RegisteredClient client = clients.findByClientId((String) request.getPrincipal());
            if (client == null
                    || !client.getClientAuthenticationMethods().contains(ClientAuthenticationMethod.NONE)
                    || !client.getAuthorizationGrantTypes().contains(AuthorizationGrantType.REFRESH_TOKEN)) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_CLIENT);
            }
            return new OAuth2ClientAuthenticationToken(client, ClientAuthenticationMethod.NONE, null);
        }

        @Override
        public boolean supports(Class<?> authentication) {
            return OAuth2ClientAuthenticationToken.class.isAssignableFrom(authentication);
        }
    }
}
