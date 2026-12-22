package xyz.catuns.imp.api.auth;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.auth.dto.LoginResponse;
import xyz.catuns.imp.api.auth.dto.MeResponse;
import xyz.catuns.imp.api.auth.dto.RefreshRequest;
import xyz.catuns.imp.api.auth.dto.RefreshResponse;
import xyz.catuns.imp.api.auth.dto.UpdateMeRequest;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRoles;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.ConflictException;
import xyz.catuns.spring.base.exception.controller.UnauthorizedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.token.JwtToken;
import xyz.catuns.spring.jwt.core.token.TokenIssuer;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    static final String REFRESH_PREFIX = "ims:refresh:";
    static final Duration REFRESH_TTL = Duration.ofDays(7);

    private final AuthenticationManager authenticationManager;
    private final TokenIssuer tokenIssuer;
    private final JwtKeys jwtKeys;
    private final RedisRevokedTokens revokedTokens;
    private final StringRedisTemplate redis;
    private final UserRepository userRepository;
    private final MeterRegistry meterRegistry;

    public LoginResponse login(LoginRequest request) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            request.email(),
                            request.password()
                    )
            );
        } catch (AuthenticationException e) {
            meterRegistry.counter("auth.failures").increment();
            throw e;
        }

        // The token carries the user's roles only. Spring Security 7 also grants a password
        // login FACTOR_PASSWORD, which a refreshed token could not repeat.
        User user = (User) authentication.getPrincipal();
        Authentication userAuthentication =
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        JwtToken accessToken = tokenIssuer.issue(userAuthentication);
        String refreshToken = UUID.randomUUID().toString();
        redis.opsForValue().set(REFRESH_PREFIX + refreshToken, request.email(), REFRESH_TTL);

        long expiration = accessToken.expiresAt().toEpochMilli();

        return new LoginResponse(accessToken.value(), refreshToken, roleNames(user), expiration);
    }

    public RefreshResponse refresh(RefreshRequest request) {
        String email = redis.opsForValue().get(REFRESH_PREFIX + request.refreshToken());
        if (email == null) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("User not found"));

        Authentication auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        JwtToken newAccessToken = tokenIssuer.issue(auth);

        // rotate refresh token
        redis.delete(REFRESH_PREFIX + request.refreshToken());
        String newRefreshToken = UUID.randomUUID().toString();
        redis.opsForValue().set(REFRESH_PREFIX + newRefreshToken, email, REFRESH_TTL);

        long expiration = newAccessToken.expiresAt().toEpochMilli();
        return new RefreshResponse(newAccessToken.value(), newRefreshToken, expiration);
    }

    public void logout(String accessToken, String refreshToken) {
        revoke(accessToken);
        if (refreshToken != null && !refreshToken.isBlank()) {
            redis.delete(REFRESH_PREFIX + refreshToken);
        }
    }

    /** Revokes an access token this service issued; an invalid or expired one needs nothing. */
    private void revoke(String accessToken) {
        try {
            JwtDecoder decoder = jwtKeys.decoder();
            Jwt jwt = decoder.decode(accessToken);
            if (jwt.getId() != null && jwt.getExpiresAt() != null) {
                revokedTokens.revoke(jwt.getId(), jwt.getExpiresAt());
            }
        } catch (JwtException ignored) {
            // not ours, or already expired: nothing to revoke
        }
    }

    public MeResponse me(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UnauthorizedException("User not found"));
        return toMeResponse(user);
    }

    @Transactional
    public MeResponse updateMe(Authentication authentication, UpdateMeRequest request) {
        User user = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UnauthorizedException("User not found"));

        if (request.email() != null && !request.email().equals(user.getEmail())
                && userRepository.existsByEmail(request.email())) {
            throw new ConflictException("Email already in use");
        }

        if (request.name() != null) {
            user.setName(request.name());
        }
        if (request.email() != null) {
            user.setEmail(request.email());
        }

        return toMeResponse(userRepository.save(user));
    }

    /** Lowercase, in enum order, as the web app expects. */
    private static List<String> roleNames(User user) {
        return UserRoles.sorted(user.getRoles()).stream().map(r -> r.name().toLowerCase()).toList();
    }

    private MeResponse toMeResponse(User user) {
        return new MeResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                roleNames(user),
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
