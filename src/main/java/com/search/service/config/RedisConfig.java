package com.search.service.config;

import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Redis configuration providing two cache regions:
 *
 *   documents — individual document GET results, TTL 30 min (long-lived)
 *   searches  — search query results keyed by {tenantId}:{query}:{page}:{size},
 *               TTL 5 min (short-lived to reflect near-real-time indexing)
 *
 * Cache eviction:
 *   DocumentService explicitly evicts "documents::{tenantId}:{id}" on
 *   write and delete operations to prevent stale reads.
 *
 * Rate limiting:
 *   {@link #rateLimitProxyManager} exposes a {@link ProxyManager} backed by
 *   Redis via Lettuce so that token-bucket state is shared across all pods,
 *   enabling stateless, horizontally-scalable rate limiting.
 */
@Configuration
public class RedisConfig {

    @Value("${app.cache.document-ttl:1800}")
    private long documentTtlSeconds;

    @Value("${app.cache.search-ttl:300}")
    private long searchTtlSeconds;

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.setHashValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public CacheManager cacheManager(RedisConnectionFactory factory) {
        GenericJackson2JsonRedisSerializer serializer = new GenericJackson2JsonRedisSerializer();

        RedisCacheConfiguration documentConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(documentTtlSeconds))
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(serializer))
                .disableCachingNullValues();

        RedisCacheConfiguration searchConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(searchTtlSeconds))
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(serializer))
                .disableCachingNullValues();

        return RedisCacheManager.builder(factory)
                .withCacheConfiguration("documents", documentConfig)
                .withCacheConfiguration("searches", searchConfig)
                .build();
    }

    /**
     * Exposes a Bucket4j {@link ProxyManager} that stores every tenant's
     * token-bucket state in Redis.
     *
     * <p>Spring Boot auto-configures Lettuce as the Redis driver when
     * {@code spring-boot-starter-data-redis} is on the classpath. The
     * {@link LettuceConnectionFactory} is therefore safe to cast and unwrap to
     * obtain the native {@link StatefulRedisConnection} that
     * {@link LettuceBasedProxyManager} requires.
     *
     * <p>Keys follow the pattern {@code rate_limit:<tenantId>} and have no
     * explicit TTL — Bucket4j manages expiry internally via its CAS protocol.
     *
     * @param factory Spring-managed Lettuce connection factory
     * @return shared proxy manager injected into {@code RateLimitFilter}
     */
    @Bean
    public ProxyManager<String> rateLimitProxyManager(RedisConnectionFactory factory) {
        LettuceConnectionFactory lettuceFactory = (LettuceConnectionFactory) factory;
        RedisClient redisClient = (RedisClient) lettuceFactory.getNativeClient();

        // Key codec: String (human-readable keys like "rate_limit:<tenantId>").
        // Value codec: byte[] (Bucket4j serialises state as raw bytes).
        // The manager type parameter matches the key type → ProxyManager<String>.
        StatefulRedisConnection<String, byte[]> connection =
                redisClient.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE));

        return LettuceBasedProxyManager.builderFor(connection)
                .build();
    }
}
