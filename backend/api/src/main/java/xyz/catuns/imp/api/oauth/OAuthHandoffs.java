package xyz.catuns.imp.api.oauth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import xyz.catuns.imp.api.oauth.dto.OAuthHandoffResponse;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

/**
 * Handoff codes: how a user signed in to the web app signs in to IMS's OAuth session without
 * typing a password again (docs/security.md, "MCP over OAuth").
 * <ol>
 *   <li>Not signed in at {@code /oauth2/authorize}, the browser goes to the web app's
 *       {@code /oauth/continue} with a request ID kept in the IMS session ({@link WebSignInEntryPoint}).</li>
 *   <li>The web app, with the user's token, asks for a code for that request ID ({@link #create}).</li>
 *   <li>The browser brings the code to {@code /oauth2/handoff}, which redeems it ({@link #redeem}) in
 *       the session holding the same request ID ({@link HandoffAuthenticationFilter}).</li>
 * </ol>
 * A code is single-use, lasts {@link #TTL}, and is stored only as its SHA-256 hash.
 */
@Component
public class OAuthHandoffs {

    static final Duration TTL = Duration.ofSeconds(60);

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final Clock clock;
    private final String handoffUrl;
    private final StringKeyGenerator codes = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 32);

    @Autowired
    OAuthHandoffs(JdbcTemplate jdbc, UserRepository users, OAuthProperties properties) {
        this(jdbc, users, properties, Clock.systemUTC());
    }

    OAuthHandoffs(JdbcTemplate jdbc, UserRepository users, OAuthProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.users = users;
        this.clock = clock;
        // IMS's own public URL, not the web app's idea of it: the browser must come back to the
        // host whose session started the sign-in, or it brings no session cookie.
        this.handoffUrl = properties.issuer() + HandoffAuthenticationFilter.HANDOFF_PATH;
    }

    /** A code for the caller, for the request ID the IMS session sent the browser out with. */
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORTER')")
    @Transactional
    public OAuthHandoffResponse create(String requestId, Authentication authentication) {
        UUID userId = users.findByEmail(authentication.getName()).map(User::getId)
                .orElseThrow(() -> new NotFoundException("User not found"));
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbc.update("DELETE FROM oauth_handoffs WHERE expires_at <= ?", now);
        String code = codes.generateKey();
        jdbc.update("INSERT INTO oauth_handoffs (code_hash, request_id, user_id, expires_at) VALUES (?, ?, ?, ?)",
                hash(code), requestId, userId, now.plus(TTL));
        return new OAuthHandoffResponse(code, TTL.toSeconds(),
                UriComponentsBuilder.fromUriString(handoffUrl).queryParam("code", code).build().toUriString());
    }

    /**
     * Uses up a code: the user's email and the request ID it was minted for, if it exists and has
     * not expired. A second redemption finds nothing.
     */
    @Transactional
    Optional<Redeemed> redeem(String code) {
        List<Redeemed> rows = jdbc.query("""
                WITH used AS (
                    DELETE FROM oauth_handoffs WHERE code_hash = ? AND expires_at > ?
                    RETURNING user_id, request_id
                )
                SELECT u.email, used.request_id FROM used JOIN users u ON u.id = used.user_id
                """, (rs, i) -> new Redeemed(rs.getString(1), rs.getString(2)),
                hash(code), OffsetDateTime.now(clock));
        return rows.stream().findFirst();
    }

    record Redeemed(String email, String requestId) {
    }

    private static String hash(String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
