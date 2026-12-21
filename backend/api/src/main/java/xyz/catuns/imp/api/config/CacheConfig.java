package xyz.catuns.imp.api.config;

import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    public static final String SESSIONS_BY_PROCESS  = "sessions-by-process";
    public static final String QUESTIONS_BY_SESSION = "questions-by-session";
    public static final String USER_ROLES           = "user-roles";
    public static final String CLIENTS              = "clients";
    public static final String SESSION_MODES        = "session-modes";
    public static final String SESSION_ROUNDS       = "session-rounds";
    public static final String PROCESS_TECHNOLOGIES = "process-technologies";

    // Jackson 3: java.time support is built in and dates are written as ISO strings by default.
    // Entries written by the Jackson 2 serializer before the upgrade may not read back; the
    // CacheErrorHandler below treats that as a miss, and the TTLs clear them within 30 minutes.
    private GenericJacksonJsonRedisSerializer redisSerializer() {
        return GenericJacksonJsonRedisSerializer.builder()
                .enableDefaultTyping(BasicPolymorphicTypeValidator.builder().allowIfSubType(Object.class).build())
                .build();
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .disableCachingNullValues()
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(redisSerializer()));

        Map<String, RedisCacheConfiguration> perCache = Map.of(
                SESSIONS_BY_PROCESS,  base.entryTtl(Duration.ofMinutes(5)),
                QUESTIONS_BY_SESSION, base.entryTtl(Duration.ofMinutes(10)),
                USER_ROLES,           base.entryTtl(Duration.ofMinutes(15)),
                CLIENTS,              base.entryTtl(Duration.ofMinutes(30)),
                SESSION_MODES,        base.entryTtl(Duration.ofMinutes(30)),
                SESSION_ROUNDS,       base.entryTtl(Duration.ofMinutes(30)),
                PROCESS_TECHNOLOGIES, base.entryTtl(Duration.ofMinutes(30)));

        // Spring Data Redis 4 evicts and clears asynchronously by default, so a read right after
        // a @CacheEvict method could still find the stale entry. Writes finish before returning.
        RedisCacheWriter writer = RedisCacheWriter.create(connectionFactory, writes -> writes.immediateWrites());
        return RedisCacheManager.builder(writer)
                .cacheDefaults(base.entryTtl(Duration.ofHours(1)))
                .withInitialCacheConfigurations(perCache)
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache GET error [{}::{}]: {}", cache.getName(), key, e.getMessage());
            }
            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Cache PUT error [{}::{}]: {}", cache.getName(), key, e.getMessage());
            }
            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache EVICT error [{}::{}]: {}", cache.getName(), key, e.getMessage());
            }
            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("Cache CLEAR error [{}]: {}", cache.getName(), e.getMessage());
            }
        };
    }
}
