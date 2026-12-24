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
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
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
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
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
 *   <li><b>Sign-in</b>: {@code /login}, a session-based form with IMS email and password, used only
 *       on the way to {@code /oauth2/authorize}. The rest of IMS stays stateless.</li>
 *   <li><b>Tokens</b>: JWTs signed with IMS's key, for the MCP resource only, granting
 *       {@code ROLE_AI_AGENT} ({@link McpAccessTokens}).</li>
 *   <li><b>Clients</b>: in {@code oauth2_registered_client}; pre-registered ones are created in
 *       Settings ({@link OAuthClientService}) and owned by their creator.</li>
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(OAuthProperties.class)
class AuthorizationServerConfig {

    /** Ahead of the sign-in chain and the jwt starter's main chain (order -100). */
    static final int AUTHORIZATION_SERVER_ORDER = -300;
    static final int LOGIN_ORDER = -200;

    static final String AUTHORIZE_PATH = "/oauth2/authorize";
    static final String REGISTER_PATH = "/oauth2/register";
    static final String LOGIN_PATH = "/login";

    @Bean
    @Order(AUTHORIZATION_SERVER_ORDER)
    SecurityFilterChain authorizationServerFilterChain(HttpSecurity http, OAuthProperties properties,
                                                       RegisteredClientRepository clients,
                                                       OAuth2AuthorizationService authorizations,
                                                       OAuth2AuthorizationConsentService consents,
                                                       AuthorizationServerSettings settings,
                                                       OAuth2TokenGenerator<?> tokenGenerator,
                                                       OAuthClientOwners owners, JwtKeys keys) {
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
                // The server checks bearer tokens on some endpoints (an initial access token at
                // registration): its own, signed with IMS's key.
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(jwt -> jwt.decoder(ownTokens(keys, properties))))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(AUTHORIZE_PATH).access(new AuthorizeAccess(owners))
                        // Open registration needs no token; the endpoint itself refuses one without it.
                        .requestMatchers(REGISTER_PATH).permitAll()
                        .anyRequest().authenticated())
                // Not signed in at /oauth2/authorize: the sign-in page, then back here.
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint(LOGIN_PATH),
                        PathPatternRequestMatcher.withDefaults().matcher(AUTHORIZE_PATH)));
        return http.build();
    }

    /**
     * The sign-in form on the way to consent. Its own authentication manager signs users in as
     * plain Spring Security users ({@link #signInUsers}): the grant stores the signed-in user as
     * JSON, and IMS's {@code User} entity is not on Spring Security's Jackson allowlist.
     */
    @Bean
    @Order(LOGIN_ORDER)
    SecurityFilterChain authorizationLoginFilterChain(HttpSecurity http, UserService users,
                                                      PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(signInUsers(users));
        provider.setPasswordEncoder(passwordEncoder);
        http.securityMatcher(LOGIN_PATH)
                .authenticationManager(new ProviderManager(provider))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .formLogin(Customizer.withDefaults());
        return http.build();
    }

    private static NimbusJwtDecoder ownTokens(JwtKeys keys, OAuthProperties properties) {
        NimbusJwtDecoder decoder = keys.decoder();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }

    private static UserDetailsService signInUsers(UserService users) {
        return email -> {
            UserDetails user = users.loadUserByUsername(email);
            return org.springframework.security.core.userdetails.User.withUsername(user.getUsername())
                    .password(user.getPassword())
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
