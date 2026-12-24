package xyz.catuns.imp.api.oauth;

import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationServerMetadata;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import java.util.List;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationValidator;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.JwtGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import xyz.catuns.imp.api.user.UserService;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.trust.TrustedIssuer;

/**
 * IMS as an OAuth 2.1 authorization server, so MCP clients that only do OAuth (Claude, ChatGPT)
 * can connect. API keys keep working next to it. See docs/security.md, "MCP over OAuth".
 * <ul>
 *   <li><b>Endpoints</b> (Spring Authorization Server): {@code /oauth2/authorize},
 *       {@code /oauth2/token}, {@code /oauth2/register} (RFC 7591, open when
 *       {@code ims.oauth.open-registration}), {@code /oauth2/revoke}, {@code /oauth2/introspect},
 *       {@code /oauth2/jwks} and {@code /.well-known/oauth-authorization-server}. The MCP side's
 *       {@code /.well-known/oauth-protected-resource} is on the main chain (SecurityConfig).</li>
 *   <li><b>Sign-in and consent</b>: in the web app ({@code ims.oauth.web-url}). Not signed in at
 *       {@code /oauth2/authorize}, the browser goes to its {@code /oauth/continue}; the web app,
 *       holding the user's token, gets a handoff code ({@link OAuthHandoffs}), and
 *       {@code /oauth2/handoff} signs this session in with it ({@link HandoffAuthenticationFilter}).
 *       Consent is the web app's {@code /oauth/consent}, which posts back to
 *       {@code /oauth2/authorize}. Only these steps use a session; the rest of IMS stays stateless.</li>
 *   <li><b>Tokens</b>: JWTs signed with IMS's key, for the MCP resource only, granting
 *       {@code ROLE_AI_AGENT} ({@link McpAccessTokens}).</li>
 *   <li><b>Clients</b>: in {@code oauth2_registered_client}; pre-registered ones are created in
 *       Settings ({@link OAuthClientService}) and owned by their creator.</li>
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(OAuthProperties.class)
class AuthorizationServerConfig {

    /** Ahead of the handoff chain and the jwt starter's main chain (order -100). */
    static final int AUTHORIZATION_SERVER_ORDER = -300;
    static final int HANDOFF_ORDER = -200;

    static final String AUTHORIZE_PATH = "/oauth2/authorize";
    static final String REGISTER_PATH = "/oauth2/register";

    @Bean
    @Order(AUTHORIZATION_SERVER_ORDER)
    SecurityFilterChain authorizationServerFilterChain(HttpSecurity http, OAuthProperties properties,
                                                       RegisteredClientRepository clients,
                                                       OAuth2AuthorizationService authorizations,
                                                       OAuth2AuthorizationConsentService consents,
                                                       AuthorizationServerSettings settings,
                                                       OAuth2TokenGenerator<?> tokenGenerator,
                                                       OAuthClientOwners owners, JwtKeys keys,
                                                       @Qualifier("corsConfigurationSource")
                                                       ObjectProvider<CorsConfigurationSource> cors) {
        McpClientRegistrationConverter registrations =
                new McpClientRegistrationConverter(McpClients.tokenSettings(properties));
        OAuth2AuthorizationServerConfigurer server = new OAuth2AuthorizationServerConfigurer();
        http.securityMatcher(server.getEndpointsMatcher())
                .with(server, config -> config
                        .registeredClientRepository(clients)
                        .authorizationService(authorizations)
                        .authorizationConsentService(consents)
                        .authorizationServerSettings(settings)
                        .tokenGenerator(tokenGenerator)
                        .authorizationEndpoint(authorization -> authorization.consentPage(properties.consentPage()))
                        .authorizationServerMetadataEndpoint(metadata -> metadata
                                .authorizationServerMetadataCustomizer(AuthorizationServerConfig::advertiseSupportedOnly))
                        .clientAuthentication(clientAuthentication -> clientAuthentication
                                .authenticationConverter(new PublicClientRefreshAuthentication.Converter())
                                .authenticationProvider(new PublicClientRefreshAuthentication.Provider(clients)))
                        .clientRegistrationEndpoint(registration -> registration
                                .openRegistrationAllowed(properties.openRegistration())
                                .authenticationProviders(providers -> providers.forEach(provider -> {
                                    if (provider instanceof OAuth2ClientRegistrationAuthenticationProvider dcr) {
                                        dcr.setRegisteredClientConverter(registrations);
                                        // Spring refuses any requested scope by default. Accept it:
                                        // the converter grants mcp alone, whatever was asked.
                                        dcr.setAuthenticationValidator(OAuth2ClientRegistrationAuthenticationValidator.DEFAULT_REDIRECT_URI_VALIDATOR
                                                .andThen(OAuth2ClientRegistrationAuthenticationValidator.DEFAULT_JWK_SET_URI_VALIDATOR));
                                    }
                                }))))
                .cors(c -> c.configurationSource(consentFormsFromWebApp(properties, cors.getIfAvailable())))
                // The server checks bearer tokens on some endpoints (an initial access token at
                // registration): its own, signed with IMS's key.
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(jwt -> jwt.decoder(ownTokens(keys, properties))))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(AUTHORIZE_PATH).access(new AuthorizeAccess(owners))
                        // Open registration needs no token; the endpoint itself refuses one without it.
                        .requestMatchers(REGISTER_PATH).permitAll()
                        .anyRequest().authenticated())
                // Not signed in at /oauth2/authorize: sign in in the web app, then back here.
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new WebSignInEntryPoint(properties.continuePage()),
                        PathPatternRequestMatcher.withDefaults().matcher(AUTHORIZE_PATH)));
        return http.build();
    }

    /**
     * {@code /oauth2/handoff}: signs the OAuth session in with a handoff code from the web app.
     * Users are signed in as plain Spring Security users ({@link #signInUsers}): the grant stores
     * the signed-in user as JSON, and IMS's {@code User} entity is not on Spring Security's Jackson
     * allowlist.
     */
    @Bean
    @Order(HANDOFF_ORDER)
    SecurityFilterChain oauthHandoffFilterChain(HttpSecurity http, OAuthHandoffs handoffs, UserService users,
                                                OAuthProperties properties) {
        http.securityMatcher(HandoffAuthenticationFilter.HANDOFF_PATH)
                .addFilterAt(new HandoffAuthenticationFilter(handoffs, signInUsers(users), properties),
                        UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(authorize -> authorize.anyRequest().denyAll());
        return http.build();
    }

    /**
     * The consent page's forms post from the web app to {@code /oauth2/authorize}, and browsers
     * send their Origin header on a cross-origin post: CORS must allow the web app there, or Spring
     * refuses the post with 403. Every other endpoint keeps the main CORS settings
     * ({@code jwt.security.cors}).
     */
    static CorsConfigurationSource consentFormsFromWebApp(OAuthProperties properties, CorsConfigurationSource defaults) {
        CorsConfiguration webApp = new CorsConfiguration();
        webApp.setAllowedOrigins(List.of(properties.webUrl()));
        webApp.setAllowedMethods(List.of("GET", "POST"));
        webApp.setAllowCredentials(true);
        RequestMatcher authorize = PathPatternRequestMatcher.withDefaults().matcher(AUTHORIZE_PATH);
        return request -> authorize.matches(request)
                ? webApp
                : defaults == null ? null : defaults.getCorsConfiguration(request);
    }

    private static NimbusJwtDecoder ownTokens(JwtKeys keys, OAuthProperties properties) {
        NimbusJwtDecoder decoder = keys.decoder();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }

    private static UserDetailsService signInUsers(UserService users) {
        return email -> {
            UserDetails user = users.loadUserByUsername(email);
            // No password: the session is signed in by handoff code, never by password.
            return org.springframework.security.core.userdetails.User.withUsername(user.getUsername())
                    .password("")
                    .authorities(user.getAuthorities())
                    .disabled(!user.isEnabled())
                    .accountLocked(!user.isAccountNonLocked())
                    .accountExpired(!user.isAccountNonExpired())
                    .credentialsExpired(!user.isCredentialsNonExpired())
                    .build();
        };
    }

    @Bean
    AuthorizationServerSettings authorizationServerSettings(OAuthProperties properties) {
        return AuthorizationServerSettings.builder().issuer(properties.issuer()).build();
    }

    @Bean
    RegisteredClientRepository registeredClientRepository(JdbcTemplate jdbc) {
        return new JdbcRegisteredClientRepository(jdbc);
    }

    @Bean
    OAuth2AuthorizationService oauth2AuthorizationService(JdbcTemplate jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbc, clients);
    }

    @Bean
    OAuth2AuthorizationConsentService oauth2AuthorizationConsentService(JdbcTemplate jdbc,
                                                                        RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationConsentService(jdbc, clients);
    }

    @Bean
    OAuth2TokenGenerator<?> oauth2TokenGenerator(JwtKeys keys, UserRepository users, OAuthProperties properties) {
        JwtGenerator accessTokens = new JwtGenerator(keys.encoder());
        accessTokens.setJwtCustomizer(new McpAccessTokenCustomizer(users, properties.resource()));
        return new DelegatingOAuth2TokenGenerator(accessTokens, new RefreshTokenGenerator());
    }

    /** The public keys at {@code /oauth2/jwks}, the same ones as {@code /.well-known/jwks.json}. */
    @Bean
    JWKSource<SecurityContext> oauth2JwkSource(JwtKeys keys) {
        return new ImmutableJWKSet<>(keys.publicJwkSet());
    }

    /** The jwt starter's chain accepts these access tokens next to IMS's own user tokens. */
    @Bean
    TrustedIssuer mcpAccessTokenIssuer(OAuthProperties properties, JwtKeys keys,
                                       OAuth2AuthorizationService authorizations) {
        return McpAccessTokens.trustedIssuer(properties, keys, authorizations);
    }

    /**
     * Spring's metadata lists everything the library can do. Narrow it to what IMS allows, so
     * clients don't pick a grant or method that will be refused: code and refresh grants only
     * (McpClients), {@code none} for public clients at the token and revocation endpoints
     * (PublicClientRefreshAuthentication), no mTLS and no DPoP (the MCP resource accepts plain
     * bearer tokens).
     */
    static void advertiseSupportedOnly(OAuth2AuthorizationServerMetadata.Builder metadata) {
        List<String> secret = List.of(
                ClientAuthenticationMethod.CLIENT_SECRET_BASIC.getValue(),
                ClientAuthenticationMethod.CLIENT_SECRET_POST.getValue());
        List<String> secretOrNone = List.of(
                ClientAuthenticationMethod.CLIENT_SECRET_BASIC.getValue(),
                ClientAuthenticationMethod.CLIENT_SECRET_POST.getValue(),
                ClientAuthenticationMethod.NONE.getValue());
        metadata.grantTypes(grants -> {
                    grants.clear();
                    grants.add(AuthorizationGrantType.AUTHORIZATION_CODE.getValue());
                    grants.add(AuthorizationGrantType.REFRESH_TOKEN.getValue());
                })
                .tokenEndpointAuthenticationMethods(methods -> replace(methods, secretOrNone))
                .tokenRevocationEndpointAuthenticationMethods(methods -> replace(methods, secretOrNone))
                .tokenIntrospectionEndpointAuthenticationMethods(methods -> replace(methods, secret))
                .scopes(scopes -> replace(scopes, List.of(OAuthProperties.MCP_SCOPE)))
                .tlsClientCertificateBoundAccessTokens(false)
                .claims(claims -> claims.remove("dpop_signing_alg_values_supported"));
    }

    private static void replace(List<String> values, List<String> with) {
        values.clear();
        values.addAll(with);
    }
}
