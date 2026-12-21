package xyz.catuns.imp.api.apikey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import xyz.catuns.imp.api.apikey.entity.ApiKey;
import xyz.catuns.imp.api.apikey.repository.ApiKeyRepository;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.token.TokenIssuer;
import xyz.catuns.spring.jwt.core.token.TokenRequest;

import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiKeyTokenProviderTest {

    private static final String LEGACY_SECRET = "legacy-secret-for-api-key-tokens-before-the-upgrade-0123456789";

    private final ApiKeyRepository repository = mock(ApiKeyRepository.class);
    private JwtKeys keys;
    private ApiKey apiKey;

    @BeforeEach
    void setup() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = JwtKeys.keyPair(generator.generateKeyPair(), "test");
        apiKey = new ApiKey();
        apiKey.setId(UUID.randomUUID());
        apiKey.setExpiresAt(Instant.now().plus(Duration.ofDays(30)));
        when(repository.findById(apiKey.getId())).thenReturn(Optional.of(apiKey));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void issuedTokenResolvesItsKeyAndExpiresWithIt() {
        ApiKeyTokenProvider provider = new ApiKeyTokenProvider(keys, "ims", repository, null);
        String token = provider.generate(apiKey).value();

        assertThat(keys.decoder().decode(token).getExpiresAt()).isEqualTo(apiKey.getExpiresAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        assertThat(provider.validate(token)).isSameAs(apiKey);
        assertThat(apiKey.getLastUsedAt()).isNotNull();
    }

    @Test
    void userTokenIsNotAnApiKeyToken() {
        ApiKeyTokenProvider provider = new ApiKeyTokenProvider(keys, "ims", repository, null);
        // Same issuer and key, but the user audience: not ours, so the request goes on to the user check.
        String userToken = new TokenIssuer(keys, "ims", Duration.ofMinutes(5))
                .issue(TokenRequest.of(apiKey.getId().toString(), Set.of("ROLE_ADMIN"))).value();

        assertThat(provider.validate(userToken)).isNull();
    }

    @Test
    void revokedKeyIsRejected() {
        ApiKeyTokenProvider provider = new ApiKeyTokenProvider(keys, "ims", repository, null);
        String token = provider.generate(apiKey).value();
        apiKey.setRevoked(true);

        assertThatThrownBy(() -> provider.validate(token)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void legacyTokenIsAcceptedOnlyWhileTheLegacySecretIsSet() {
        String legacy = legacyToken(apiKey.getId());

        assertThat(new ApiKeyTokenProvider(keys, "ims", repository, JwtKeys.secret(LEGACY_SECRET, null))
                .validate(legacy)).isSameAs(apiKey);
        assertThat(new ApiKeyTokenProvider(keys, "ims", repository, null).validate(legacy)).isNull();
    }

    /** As jwt 1.x issued them: HMAC with JWT_SECRET, issuer api, sub the key ID, no audience. */
    private static String legacyToken(UUID apiKeyId) {
        JwtKeys legacyKeys = JwtKeys.secret(LEGACY_SECRET, null);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("api").subject(apiKeyId.toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plus(Duration.ofDays(30)))
                .build();
        return legacyKeys.encoder().encode(JwtEncoderParameters.from(
                JwsHeader.with(legacyKeys.algorithm()).build(), claims)).getTokenValue();
    }
}
