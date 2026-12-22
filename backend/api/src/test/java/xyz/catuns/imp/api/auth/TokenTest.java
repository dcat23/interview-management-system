package xyz.catuns.imp.api.auth;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.apikey.dto.CreateApiKeyRequest;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.jwt.core.key.JwtKeys;

import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The tokens IMS issues on jwt starter 2.x: their claims, the JWKS other services verify them
 * with, and the API-key bearer tokens next to them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class TokenTest {

    private static final String EMAIL = "token-test@example.com";
    private static final String INACTIVE_EMAIL = "token-test-inactive@example.com";
    private static final String PASSWORD = "TestPassword123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtKeys jwtKeys;

    @BeforeEach
    void setup() {
        user(EMAIL, true);
        user(INACTIVE_EMAIL, false);
    }

    @Test
    @DisplayName("a user token: iss ims, sub the email, uid the user ID, roles only, RS256")
    void userTokenClaims() throws Exception {
        Jwt jwt = jwtKeys.decoder().decode(login(EMAIL));
        User user = userRepository.findByEmail(EMAIL).orElseThrow();

        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ims");
        assertThat(jwt.getSubject()).isEqualTo(EMAIL);
        assertThat(jwt.getClaimAsString("uid")).isEqualTo(user.getId().toString());
        assertThat(jwt.getAudience()).containsExactly("ims");
        assertThat(jwt.getClaimAsStringList("authorities")).containsExactly("ROLE_SUPPORTER");
        assertThat(jwt.getId()).isNotBlank();
    }

    @Test
    @DisplayName("the JWKS is public and verifies IMS tokens")
    void jwksVerifiesTokens() throws Exception {
        String body = mockMvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JWKSet jwks = JWKSet.parse(body);
        assertThat(jwks.getKeys()).hasSize(1);
        assertThat(jwks.getKeys().getFirst().isPrivate()).isFalse();

        String token = login(EMAIL);
        RSAKey key = jwks.getKeys().getFirst().toRSAKey();
        Jwt jwt = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build().decode(token);
        assertThat(jwt.getHeaders()).containsEntry("kid", key.getKeyID());
    }

    @Test
    @DisplayName("a token signed with another key is rejected")
    void foreignSignatureRejected() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        JwtKeys other = JwtKeys.keyPair(generator.generateKeyPair(), jwtKeys.keyId());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ims").subject(EMAIL).audience(List.of("ims"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .claim("authorities", List.of("ROLE_ADMIN"))
                .build();
        String forged = other.encoder().encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).keyId(other.keyId()).build(), claims)).getTokenValue();

        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("an inactive user cannot log in")
    void inactiveUserCannotLogIn() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(INACTIVE_EMAIL, PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("an API-key bearer token authenticates as AI agent until the key is revoked")
    void apiKeyBearerToken() throws Exception {
        String userToken = login(EMAIL);
        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api-keys")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateApiKeyRequest("token-test", 30))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String bearer = created.get("bearerToken").asString();

        Jwt jwt = jwtKeys.decoder().decode(bearer);
        assertThat(jwt.getAudience()).containsExactly("ims-api-key");
        assertThat(jwt.getSubject()).isEqualTo(created.get("id").asString());

        // /auth/me resolves the caller by name: for an API key, the owner's email.
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL));

        mockMvc.perform(delete("/api-keys/" + created.get("id").asString())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + bearer))
                .andExpect(status().isUnauthorized());
    }

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asString();
    }

    private void user(String email, boolean active) {
        if (!userRepository.existsByEmail(email)) {
            User user = new User();
            user.setName("Token Tester");
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setRoles(java.util.Set.of(UserRole.SUPPORTER));
            user.setActive(active);
            userRepository.save(user);
        }
    }
}
