package xyz.catuns.imp.api.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;
import xyz.catuns.imp.api.apikey.ApiKeyAuthFilter;
import xyz.catuns.imp.api.apikey.ApiKeyTokenProvider;
import xyz.catuns.imp.api.apikey.repository.ApiKeyRepository;
import xyz.catuns.imp.api.auth.RedisRevokedTokens;
import xyz.catuns.imp.api.auth.UserIdClaim;
import xyz.catuns.imp.api.oauth.OAuthProperties;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.jwt.autoconfigure.properties.JwtSecurityProperties;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.security.OrderedSecurityFilterChain;
import xyz.catuns.spring.jwt.security.configurer.JwtSecurityConfigurer;
import xyz.catuns.spring.jwt.security.configurer.JwtSecurityExtension;

/**
 * Security on jwt starter 2.x. The starter's configurer builds the filter chain: IMS-issued user tokens
 * (self-trust, issuer {@code jwt.issuer}), the {@code jwt.security.public-paths}, CORS, the 401
 * and 403 ProblemDetail responses, and {@code /.well-known/jwks.json}. This adds IMS's own parts:
 * <ul>
 *   <li>users from {@code UserService} (a UserDetailsService) with the delegating password
 *       encoder the 1.x starter used, so stored {@code {bcrypt}} hashes keep verifying;</li>
 *   <li>logged-out tokens, checked by the starter through {@link RedisRevokedTokens};</li>
 *   <li>the {@code uid} claim on user tokens ({@link UserIdClaim});</li>
 *   <li>{@link ApiKeyAuthFilter} and {@link RequestLoggingFilter}, added to the starter's chain by
 *       a {@link JwtSecurityExtension};</li>
 *   <li>the protected resource metadata MCP clients use to find IMS's OAuth authorization server
 *       (package {@code oauth}, whose chains come before this one).</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
@EnableJpaAuditing
class SecurityConfig {

    /**
     * The starter's default chain, declared here because the starter's own backs off: with the
     * actuator on the classpath, Spring Boot 4 registers {@code managementSecurityFilterChain}
     * first, and the starter's chain is {@code @ConditionalOnMissingBean(SecurityFilterChain)}.
     */
    @Bean
    SecurityFilterChain jwtSecurityFilterChain(HttpSecurity http, JwtSecurityProperties properties,
                                               OAuthProperties oauth) throws Exception {
        JwtSecurityConfigurer jwt = JwtSecurityConfigurer.jwt();
        if (!properties.cors().enabled()) {
            jwt.withoutCors();
        }
        http.with(jwt, Customizer.withDefaults());
        // /.well-known/oauth-protected-resource (RFC 9728): where an MCP client finds IMS's
        // authorization server. A 401 points to it in WWW-Authenticate.
        http.oauth2ResourceServer(resourceServer -> resourceServer.protectedResourceMetadata(metadata -> metadata
                .protectedResourceMetadataCustomizer(resource -> resource
                        .resourceName("Interview Management System")
                        .authorizationServer(oauth.issuer())
                        .scope(OAuthProperties.MCP_SCOPE)
                        .tlsClientCertificateBoundAccessTokens(false))));
        http.authorizeHttpRequests(auth -> {
            if (!properties.publicPaths().isEmpty()) {
                auth.requestMatchers(properties.publicPaths().toArray(String[]::new)).permitAll();
            }
            auth.anyRequest().authenticated();
        });
        return new OrderedSecurityFilterChain(http.build(), properties.chain().order());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    RedisRevokedTokens revokedTokens(StringRedisTemplate redis) {
        return new RedisRevokedTokens(redis);
    }

    @Bean
    UserIdClaim userIdClaim() {
        return new UserIdClaim();
    }

    @Bean
    ApiKeyTokenProvider apiKeyTokenProvider(JwtKeys jwtKeys, @Value("${jwt.issuer}") String issuer,
                                            @Value("${ims.api-keys.legacy-secret:}") String legacySecret,
                                            ApiKeyRepository apiKeyRepository) {
        JwtKeys legacy = StringUtils.hasText(legacySecret) ? JwtKeys.secret(legacySecret, null) : null;
        return new ApiKeyTokenProvider(jwtKeys, issuer, apiKeyRepository, legacy);
    }

    /**
     * Adds IMS's filters to the starter's chain. They are made here, not as beans: a Filter bean
     * would also be registered with the servlet container and run outside the security chain.
     */
    @Bean
    JwtSecurityExtension imsFilters(ApiKeyRepository apiKeyRepository, ApiKeyTokenProvider apiKeyTokenProvider,
                                    UserRepository userRepository) {
        return (http, entryPoint) -> {
            ApiKeyAuthFilter apiKeyAuthFilter = new ApiKeyAuthFilter(apiKeyRepository, apiKeyTokenProvider, userRepository);
            apiKeyAuthFilter.setAuthenticationEntryPoint(entryPoint);
            http.addFilterBefore(apiKeyAuthFilter, BearerTokenAuthenticationFilter.class);
            // Logs every request, including ones rejected before authentication.
            http.addFilterBefore(new RequestLoggingFilter(), ApiKeyAuthFilter.class);
        };
    }

    /**
     * The starter's resolver, except that a request {@link ApiKeyAuthFilter} has already
     * authenticated (an API-key bearer JWT) is not checked again as a user token.
     */
    @Bean
    BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
        return (HttpServletRequest request) ->
                SecurityContextHolder.getContext().getAuthentication() != null ? null : delegate.resolve(request);
    }
}
