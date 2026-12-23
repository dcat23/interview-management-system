package xyz.catuns.imp.api.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import xyz.catuns.spring.jwt.core.trust.RevokedTokens;

import java.time.Duration;
import java.time.Instant;

/**
 * Logged-out access tokens, by token ID ({@code jti}), kept until the token would have expired.
 * The jwt starter checks every IMS-issued token against this (it is IMS's only RevokedTokens bean).
 */
@RequiredArgsConstructor
public class RedisRevokedTokens implements RevokedTokens {

    static final String PREFIX = "ims:revoked:";

    private final StringRedisTemplate redis;

    @Override
    public boolean isRevoked(String tokenId) {
        return Boolean.TRUE.equals(redis.hasKey(PREFIX + tokenId));
    }

    public void revoke(String tokenId, Instant expiresAt) {
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        if (!remaining.isNegative() && !remaining.isZero()) {
            redis.opsForValue().set(PREFIX + tokenId, "1", remaining);
        }
    }
}
