package xyz.catuns.imp.api.oauth;

import java.net.URI;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import xyz.catuns.imp.api.oauth.dto.OAuthAppResponse;
import xyz.catuns.imp.api.oauth.dto.OAuthConnectionResponse;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

/**
 * Connected apps: the clients holding a live grant for a user, and the client details the consent
 * page shows. A grant's principal is the user's email (the OAuth session signs users in by email).
 */
@Service
public class OAuthConnections {

    private final JdbcTemplate jdbc;
    private final String authorizeUrl;

    OAuthConnections(JdbcTemplate jdbc, OAuthProperties properties) {
        this.jdbc = jdbc;
        this.authorizeUrl = properties.issuer() + AuthorizationServerConfig.AUTHORIZE_PATH;
    }

    /** The caller's connected apps, most recently used first. */
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORTER')")
    public List<OAuthConnectionResponse> list(Authentication authentication) {
        return jdbc.query("""
                SELECT c.client_id, c.client_name, (o.registered_client_id IS NOT NULL) AS pre_registered,
                       string_agg(DISTINCT a.authorized_scopes, ',') AS scopes,
                       min(a.authorization_code_issued_at) AS connected_at,
                       max(a.access_token_issued_at) AS last_token_at
                  FROM oauth2_authorization a
                  JOIN oauth2_registered_client c ON c.id = a.registered_client_id
                  LEFT JOIN oauth_client_owners o ON o.registered_client_id = c.id
                 WHERE a.principal_name = ?
                   AND (a.refresh_token_expires_at > now() OR a.access_token_expires_at > now())
                 GROUP BY c.client_id, c.client_name, o.registered_client_id
                 ORDER BY last_token_at DESC NULLS LAST
                """, (rs, i) -> new OAuthConnectionResponse(
                        rs.getString("client_id"),
                        rs.getString("client_name"),
                        scopes(rs.getString("scopes")),
                        rs.getBoolean("pre_registered"),
                        instant(rs.getTimestamp("connected_at")),
                        instant(rs.getTimestamp("last_token_at"))),
                authentication.getName());
    }

    /**
     * Disconnects an app: deletes the caller's grants for it and their consent, so its tokens stop
     * working at once (McpAccessTokens checks the grant on every call) and the next sign-in asks
     * again. The client itself stays; a pre-registered one is deleted in Settings, OAuth clients.
     */
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORTER')")
    @Transactional
    public void disconnect(String clientId, Authentication authentication) {
        String email = authentication.getName();
        int grants = jdbc.update("""
                DELETE FROM oauth2_authorization
                 WHERE principal_name = ?
                   AND registered_client_id = (SELECT id FROM oauth2_registered_client WHERE client_id = ?)
                """, email, clientId);
        int consents = jdbc.update("""
                DELETE FROM oauth2_authorization_consent
                 WHERE principal_name = ?
                   AND registered_client_id = (SELECT id FROM oauth2_registered_client WHERE client_id = ?)
                """, email, clientId);
        if (grants == 0 && consents == 0) {
            throw new NotFoundException("No connection to " + clientId);
        }
    }

    /** What the consent page shows about a client, by its public {@code client_id}. */
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORTER')")
    public OAuthAppResponse app(String clientId) {
        return jdbc.query("""
                SELECT c.client_id, c.client_name, c.redirect_uris, (o.registered_client_id IS NOT NULL) AS pre_registered
                  FROM oauth2_registered_client c
                  LEFT JOIN oauth_client_owners o ON o.registered_client_id = c.id
                 WHERE c.client_id = ?
                """, (rs, i) -> new OAuthAppResponse(
                        rs.getString("client_id"),
                        rs.getString("client_name"),
                        hosts(rs.getString("redirect_uris")),
                        rs.getBoolean("pre_registered"),
                        authorizeUrl),
                clientId).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("No OAuth client " + clientId));
    }

    private static List<String> scopes(String joined) {
        if (!StringUtils.hasText(joined)) {
            return List.of();
        }
        return Arrays.stream(joined.split(",")).map(String::trim).filter(StringUtils::hasText).distinct().toList();
    }

    private static List<String> hosts(String redirectUris) {
        if (!StringUtils.hasText(redirectUris)) {
            return List.of();
        }
        return Arrays.stream(redirectUris.split(","))
                .map(String::trim)
                .map(uri -> {
                    try {
                        return URI.create(uri).getHost();
                    } catch (IllegalArgumentException e) {
                        return null;
                    }
                })
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
