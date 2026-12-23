package xyz.catuns.imp.api.apikey;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import xyz.catuns.imp.api.apikey.entity.ApiKey;
import xyz.catuns.imp.api.apikey.repository.ApiKeyRepository;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.token.JwtToken;
import xyz.catuns.spring.jwt.core.token.TokenIssuer;
import xyz.catuns.spring.jwt.core.token.TokenRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Issues and validates the JWT presented as an {@link ApiKey}'s {@code Authorization: Bearer}
 * credential — the transport MCP hosted connector UIs (Claude, Perplexity) expect, since their
 * "add connector" auth field takes a bearer token, not an arbitrary custom header. The
 * {@code aik_}-prefixed random string is still used for the {@code X-API-Key} REST path (see
 * {@link ApiKeyAuthFilter}).
 * <p>
 * The token is signed with IMS's own key and carries only the {@link ApiKey}'s id, as
 * {@code sub}, and the audience {@value #AUDIENCE}. That audience keeps it from passing as a user
 * token, here (IMS's self-trust accepts only the audience {@code ims}) or at a service IMS
 * relays tokens to. Its expiry is the key's own. {@link #validate} re-resolves the row on every
 * call, so revocation is enforced, and touches {@code lastUsedAt}, exactly like the
 * {@code X-API-Key} path.
 * <p>
 * Bearer tokens issued before the jwt 2.x upgrade were HMAC-signed with {@code JWT_SECRET}. While
 * {@code ims.api-keys.legacy-secret} is set they are still accepted, so MCP connectors keep working
 * until their keys expire or are replaced.
 */
public class ApiKeyTokenProvider {

    public static final String AUDIENCE = "ims-api-key";

    private final TokenIssuer issuer;
    private final NimbusJwtDecoder decoder;
    private final NimbusJwtDecoder legacyDecoder;
    private final ApiKeyRepository apiKeyRepository;

    public ApiKeyTokenProvider(JwtKeys keys, String issuer, ApiKeyRepository apiKeyRepository, JwtKeys legacyKeys) {
        // The expiry passed here is replaced by each key's own, in generate().
        this.issuer = new TokenIssuer(keys, issuer, Duration.ofDays(1));
        this.decoder = keys.decoder();
        this.decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), audience()));
        this.legacyDecoder = legacyKeys == null ? null : legacyKeys.decoder();
        this.apiKeyRepository = apiKeyRepository;
    }

    public JwtToken generate(ApiKey apiKey) {
        TokenRequest request = TokenRequest.of(apiKey.getId().toString(), Set.of())
                .withAudiences(List.of(AUDIENCE));
        return issuer.issue(request, claims -> claims.expiresAt(apiKey.getExpiresAt()));
    }

    /**
     * The key a bearer token stands for, or {@code null} if the token is not an API-key token
     * (so the request can go on to the user-token check).
     *
     * @throws BadCredentialsException if it is one, but its key is unknown, revoked or expired
     */
    public ApiKey validate(String token) {
        Jwt jwt = decode(token);
        if (jwt == null) {
            return null;
        }
        UUID apiKeyId;
        try {
            apiKeyId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
        ApiKey apiKey = apiKeyRepository.findById(apiKeyId)
                .orElseThrow(() -> new BadCredentialsException("API key not found"));
        if (apiKey.isRevoked()) {
            throw new BadCredentialsException("API key has been revoked");
        }
        if (apiKey.getExpiresAt().isBefore(Instant.now())) {
            throw new BadCredentialsException("API key has expired");
        }
        apiKey.setLastUsedAt(Instant.now());
        return apiKeyRepository.save(apiKey);
    }

    private Jwt decode(String token) {
        List<NimbusJwtDecoder> decoders = new ArrayList<>(2);
        decoders.add(decoder);
        if (legacyDecoder != null) {
            decoders.add(legacyDecoder);
        }
        for (NimbusJwtDecoder candidate : decoders) {
            try {
                return candidate.decode(token);
            } catch (JwtException ignored) {
                // try the next, or not an API-key token
            }
        }
        return null;
    }

    private static OAuth2TokenValidator<Jwt> audience() {
        OAuth2Error error = new OAuth2Error("invalid_token", "Not an API-key token", null);
        return jwt -> jwt.getAudience() != null && jwt.getAudience().contains(AUDIENCE)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(error);
    }
}
