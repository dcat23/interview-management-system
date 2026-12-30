package xyz.catuns.imp.api.edupulse;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import xyz.catuns.imp.api.config.RequestLoggingFilter;

import java.util.List;

/**
 * The only place IMS accepts EduPulse's Auth0 tokens: a chain for {@code /edupulse/**} alone, with its own decoder.
 * The issuer is deliberately not in {@code jwt.trust.issuers}: other endpoints limit what candidates see by IMS's
 * own roles, which these tokens do not have. IMS's tokens are refused here in turn.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EduPulseProperties.class)
class EduPulseSecurityConfig {

    /** What an EduPulse role needs to take quizzes. Without a role in Auth0, a token does not have it. */
    static final String PERMISSION = "quiz:take";

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    SecurityFilterChain eduPulseSecurityFilterChain(HttpSecurity http, EduPulseProperties properties) throws Exception {
        http.securityMatcher("/edupulse/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new RequestLoggingFilter(), AnonymousAuthenticationFilter.class);
        if (!properties.enabled()) {
            http.authorizeHttpRequests(auth -> auth.anyRequest().denyAll());
            return http.build();
        }
        http.authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority(PERMISSION));
        http.oauth2ResourceServer(server -> server.jwt(jwt -> jwt
                .decoder(decoder(properties)).jwtAuthenticationConverter(permissions())));
        return http.build();
    }

    private static NimbusJwtDecoder decoder(EduPulseProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwkSetUri()).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                        audiences -> audiences != null && audiences.contains(properties.audience()))));
        return decoder;
    }

    private static JwtAuthenticationConverter permissions() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("permissions");
        authorities.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
