package xyz.catuns.imp.api.oauth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.jwt.core.key.JwtKeys;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.contains;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MCP over OAuth end to end: discovery, dynamic and pre-registered clients, sign-in and consent,
 * tokens, refresh, and what an access token may and may not do.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OAuthFlowTest {

    private static final String ISSUER = "http://localhost";
    private static final String REDIRECT_URI = "https://agent.example.com/oauth/callback";
    private static final String PASSWORD = "TestPassword123!";
    private static final String SUPPORTER = "oauth-supporter@example.com";
    private static final String OTHER_SUPPORTER = "oauth-other-supporter@example.com";
    private static final String MARKETER = "oauth-marketer@example.com";
    private static final Pattern CONSENT_STATE = Pattern.compile("name=\"state\"\\s+value=\"([^\"]+)\"");

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtKeys jwtKeys;

    @BeforeEach
    void users() {
        saveUser(SUPPORTER, UserRole.SUPPORTER);
        saveUser(OTHER_SUPPORTER, UserRole.SUPPORTER);
        saveUser(MARKETER, UserRole.MARKETER);
    }

    // ---- discovery ----

    @Test
    @DisplayName("a 401 on the MCP endpoint points to the protected resource metadata")
    void unauthenticatedMcpPointsToMetadata() throws Exception {
        mockMvc.perform(get("/mcp/sse"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                        org.hamcrest.Matchers.containsString("resource_metadata=\"" + ISSUER + "/.well-known/oauth-protected-resource\"")));
    }

    @Test
    @DisplayName("the protected resource metadata names IMS as the authorization server, scope mcp")
    void protectedResourceMetadata() throws Exception {
        mockMvc.perform(get("/.well-known/oauth-protected-resource"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resource").value(ISSUER))
                .andExpect(jsonPath("$.authorization_servers[0]").value(ISSUER))
                .andExpect(jsonPath("$.scopes_supported[0]").value("mcp"))
                .andExpect(jsonPath("$.tls_client_certificate_bound_access_tokens").value(false));
    }

    @Test
    @DisplayName("the authorization server metadata lists the endpoints, registration and PKCE, and only what IMS allows")
    void authorizationServerMetadata() throws Exception {
        mockMvc.perform(get("/.well-known/oauth-authorization-server"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value(ISSUER))
                .andExpect(jsonPath("$.authorization_endpoint").value(ISSUER + "/oauth2/authorize"))
                .andExpect(jsonPath("$.token_endpoint").value(ISSUER + "/oauth2/token"))
                .andExpect(jsonPath("$.registration_endpoint").value(ISSUER + "/oauth2/register"))
                .andExpect(jsonPath("$.code_challenge_methods_supported").value(contains("S256")))
                .andExpect(jsonPath("$.grant_types_supported").value(contains("authorization_code", "refresh_token")))
                .andExpect(jsonPath("$.token_endpoint_auth_methods_supported")
                        .value(contains("client_secret_basic", "client_secret_post", "none")))
                .andExpect(jsonPath("$.revocation_endpoint_auth_methods_supported")
                        .value(contains("client_secret_basic", "client_secret_post", "none")))
                .andExpect(jsonPath("$.introspection_endpoint_auth_methods_supported")
                        .value(contains("client_secret_basic", "client_secret_post")))
                .andExpect(jsonPath("$.scopes_supported").value(contains("mcp")))
                .andExpect(jsonPath("$.tls_client_certificate_bound_access_tokens").value(false))
                .andExpect(jsonPath("$.dpop_signing_alg_values_supported").doesNotExist());
    }

    // ---- dynamic registration ----

    @Test
    @DisplayName("open registration: a public client gets code + refresh grants and scope mcp, whatever it asked for")
    void dynamicRegistrationIsRestricted() throws Exception {
        JsonNode client = register(Map.of(
                "client_name", "Some Agent",
                "redirect_uris", List.of(REDIRECT_URI),
                "token_endpoint_auth_method", "none",
                "grant_types", List.of("authorization_code", "refresh_token", "client_credentials"),
                "scope", "mcp admin"));

        assertThat(client.get("client_id").asString()).isNotBlank();
        assertThat(client.has("client_secret")).isFalse();
        assertThat(client.get("scope").asString()).isEqualTo("mcp");
        assertThat(client.get("grant_types").values().stream().map(JsonNode::asString))
                .containsExactlyInAnyOrder("authorization_code", "refresh_token");
    }

    @Test
    @DisplayName("registration refuses a redirect URI that is not HTTPS or localhost")
    void dynamicRegistrationRefusesPlainHttp() throws Exception {
        mockMvc.perform(post("/oauth2/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "client_name", "Bad Agent",
                                "redirect_uris", List.of("http://agent.example.com/callback"),
                                "token_endpoint_auth_method", "none"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_redirect_uri"));
    }

    // ---- sign-in, consent, tokens ----

    @Test
    @DisplayName("not signed in: /oauth2/authorize sends the browser to the IMS sign-in page, and back")
    void signInThenConsent() throws Exception {
        String clientId = register(publicClient()).get("client_id").asString();
        Pkce pkce = Pkce.create();
        String authorize = authorizeUrl(clientId, pkce);

        MvcResult start = mockMvc.perform(get(authorize)).andExpect(status().is3xxRedirection()).andReturn();
        assertThat(start.getResponse().getRedirectedUrl()).endsWith("/login");
        MockHttpSession session = (MockHttpSession) start.getRequest().getSession();

        mockMvc.perform(get("/login").session(session))
                .andExpect(status().isOk());
        MvcResult signedIn = mockMvc.perform(post("/login").session(session).with(csrf())
                        .param("username", SUPPORTER).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection()).andReturn();
        String back = signedIn.getResponse().getRedirectedUrl();
        assertThat(back).contains("/oauth2/authorize");

        String consentPage = mockMvc.perform(get(back).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(consentPage).contains("mcp");
    }

    @Test
    @DisplayName("a wrong password stays on the sign-in page")
    void wrongPasswordFails() throws Exception {
        mockMvc.perform(post("/login").with(csrf()).param("username", SUPPORTER).param("password", "nope"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string(HttpHeaders.LOCATION, "/login?error"));
    }

    @Test
    @DisplayName("public client: code with PKCE, a token for the MCP resource with ROLE_AI_AGENT only, then refresh")
    void publicClientFullFlow() throws Exception {
        String clientId = register(publicClient()).get("client_id").asString();
        Pkce pkce = Pkce.create();
        String code = authorizeAndConsent(clientId, pkce, user(SUPPORTER).roles("SUPPORTER"));

        JsonNode tokens = token(post("/oauth2/token")
                .param("grant_type", "authorization_code").param("code", code)
                .param("redirect_uri", REDIRECT_URI).param("client_id", clientId)
                .param("code_verifier", pkce.verifier()));
        String accessToken = tokens.get("access_token").asString();
        String refreshToken = tokens.get("refresh_token").asString();
        assertThat(refreshToken).isNotBlank();

        Jwt jwt = jwtKeys.decoder().decode(accessToken);
        User supporter = userRepository.findByEmail(SUPPORTER).orElseThrow();
        assertThat(jwt.getIssuer().toString()).isEqualTo(ISSUER);
        assertThat(jwt.getAudience()).containsExactly(ISSUER);
        assertThat(jwt.getSubject()).isEqualTo(SUPPORTER);
        assertThat(jwt.getClaimAsString("uid")).isEqualTo(supporter.getId().toString());
        assertThat(jwt.getClaimAsString("client_id")).isEqualTo(clientId);
        assertThat(jwt.getClaimAsStringList("scope")).containsExactly("mcp");

        // An AI agent's rights: what ROLE_AI_AGENT may do, not what the supporter may.
        mockMvc.perform(get("/clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api-keys").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isForbidden());

        // A public client refreshes with its client_id alone; the refresh token rotates.
        JsonNode refreshed = token(post("/oauth2/token")
                .param("grant_type", "refresh_token").param("refresh_token", refreshToken)
                .param("client_id", clientId));
        assertThat(refreshed.get("refresh_token").asString()).isNotEqualTo(refreshToken);
        mockMvc.perform(get("/clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshed.get("access_token").asString()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/oauth2/token")
                        .param("grant_type", "refresh_token").param("refresh_token", refreshToken)
                        .param("client_id", clientId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_grant"));
    }

    @Test
    @DisplayName("without the PKCE verifier the code is refused")
    void codeNeedsVerifier() throws Exception {
        String clientId = register(publicClient()).get("client_id").asString();
        String code = authorizeAndConsent(clientId, Pkce.create(), user(SUPPORTER).roles("SUPPORTER"));

        mockMvc.perform(post("/oauth2/token")
                        .param("grant_type", "authorization_code").param("code", code)
                        .param("redirect_uri", REDIRECT_URI).param("client_id", clientId)
                        .param("code_verifier", Pkce.create().verifier()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("only admins and supporters may authorize an agent")
    void marketerCannotAuthorize() throws Exception {
        String clientId = register(publicClient()).get("client_id").asString();
        mockMvc.perform(get(authorizeUrl(clientId, Pkce.create())).with(user(MARKETER).roles("MARKETER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a revoked access token stops working at once")
    void revokedTokenRejected() throws Exception {
        String clientId = register(publicClient()).get("client_id").asString();
        Pkce pkce = Pkce.create();
        String code = authorizeAndConsent(clientId, pkce, user(SUPPORTER).roles("SUPPORTER"));
        String accessToken = token(post("/oauth2/token")
                .param("grant_type", "authorization_code").param("code", code)
                .param("redirect_uri", REDIRECT_URI).param("client_id", clientId)
                .param("code_verifier", pkce.verifier())).get("access_token").asString();

        mockMvc.perform(post("/oauth2/revoke").param("token", accessToken).param("client_id", clientId)
                        .param("token_type_hint", "access_token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    // ---- pre-registered clients ----

    @Test
    @DisplayName("pre-registered client: created in Settings, used with its secret by its owner only, deleted with its tokens")
    void preRegisteredClient() throws Exception {
        String ownerToken = login(SUPPORTER);
        String created = mockMvc.perform(post("/oauth-clients")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "My ChatGPT connector", "redirectUris", List.of(REDIRECT_URI)))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode client = objectMapper.readTree(created);
        String id = client.get("id").asString();
        String clientId = client.get("clientId").asString();
        String secret = client.get("clientSecret").asString();
        assertThat(clientId).startsWith("ims_");
        assertThat(client.get("authorizationServer").asString()).isEqualTo(ISSUER);

        // Listed for its owner, without the secret; not for anyone else.
        mockMvc.perform(get("/oauth-clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clientId").value(clientId))
                .andExpect(jsonPath("$[0].clientSecret").doesNotExist());
        mockMvc.perform(get("/oauth-clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + login(OTHER_SUPPORTER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Another supporter cannot sign in through it.
        mockMvc.perform(get(authorizeUrl(clientId, Pkce.create())).with(user(OTHER_SUPPORTER).roles("SUPPORTER")))
                .andExpect(status().isForbidden());

        // Its owner can, and the client authenticates with its secret.
        Pkce pkce = Pkce.create();
        String code = authorizeAndConsent(clientId, pkce, user(SUPPORTER).roles("SUPPORTER"));
        JsonNode tokens = token(post("/oauth2/token").with(httpBasic(clientId, secret))
                .param("grant_type", "authorization_code").param("code", code)
                .param("redirect_uri", REDIRECT_URI).param("code_verifier", pkce.verifier()));
        String accessToken = tokens.get("access_token").asString();
        mockMvc.perform(get("/clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());

        // Without the secret, the token endpoint refuses it.
        mockMvc.perform(post("/oauth2/token").with(httpBasic(clientId, "wrong"))
                        .param("grant_type", "refresh_token").param("refresh_token", tokens.get("refresh_token").asString()))
                .andExpect(status().isUnauthorized());

        // Another supporter cannot delete it; its owner can, and its token stops working.
        mockMvc.perform(delete("/oauth-clients/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + login(OTHER_SUPPORTER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/oauth-clients/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a pre-registered client's redirect URIs must be HTTPS or localhost")
    void preRegisteredClientRefusesPlainHttp() throws Exception {
        mockMvc.perform(post("/oauth-clients")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(SUPPORTER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Bad", "redirectUris", List.of("http://agent.example.com/cb")))))
                .andExpect(status().isBadRequest());
    }

    // ---- helpers ----

    private Map<String, Object> publicClient() {
        return Map.of(
                "client_name", "Test Agent " + UUID.randomUUID(),
                "redirect_uris", List.of(REDIRECT_URI),
                "token_endpoint_auth_method", "none",
                "grant_types", List.of("authorization_code", "refresh_token"),
                "response_types", List.of("code"),
                "scope", "mcp");
    }

    private JsonNode register(Map<String, Object> registration) throws Exception {
        String body = mockMvc.perform(post("/oauth2/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registration)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private static String authorizeUrl(String clientId, Pkce pkce) {
        return UriComponentsBuilder.fromPath("/oauth2/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", REDIRECT_URI)
                .queryParam("scope", "mcp")
                .queryParam("state", "client-state")
                .queryParam("code_challenge", pkce.challenge())
                .queryParam("code_challenge_method", "S256")
                .encode().build().toUriString();
    }

    /** Asks for a code as the given user, approves the consent page, and returns the code. */
    private String authorizeAndConsent(String clientId, Pkce pkce, RequestPostProcessor asUser) throws Exception {
        String consentPage = mockMvc.perform(get(authorizeUrl(clientId, pkce)).with(asUser))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher state = CONSENT_STATE.matcher(consentPage);
        assertThat(state.find()).as("consent page state").isTrue();

        MvcResult approved = mockMvc.perform(post("/oauth2/authorize").with(asUser)
                        .param("client_id", clientId).param("state", state.group(1)).param("scope", "mcp"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String location = approved.getResponse().getRedirectedUrl();
        assertThat(location).startsWith(REDIRECT_URI);
        Map<String, List<String>> query = UriComponentsBuilder.fromUriString(location).build().getQueryParams();
        assertThat(query.get("state")).containsExactly("client-state");
        return query.get("code").getFirst();
    }

    private JsonNode token(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        String body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asString();
    }

    private void saveUser(String email, UserRole role) {
        if (!userRepository.existsByEmail(email)) {
            User user = new User();
            user.setName("OAuth Tester");
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setRoles(Set.of(role));
            user.setActive(true);
            userRepository.save(user);
        }
    }

    private record Pkce(String verifier, String challenge) {
        static Pkce create() throws Exception {
            String verifier = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(UUID.randomUUID().toString().repeat(2).getBytes(StandardCharsets.US_ASCII));
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return new Pkce(verifier, Base64.getUrlEncoder().withoutPadding().encodeToString(hash));
        }
    }
}
