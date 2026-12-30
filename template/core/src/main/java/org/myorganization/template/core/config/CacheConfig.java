package org.myorganization.template.core.config;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;

import org.myorganization.template.domain.dto.ParameterDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;

import com.github.benmanes.caffeine.cache.Caffeine;

import io.lettuce.core.ClientOptions;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cache configuration: Spring cache abstraction backed by Caffeine (local to each node) or Redis
 * (shared by all nodes), chosen by {@code template.cache.type}.
 *
 * <ul>
 *   <li>{@code local} and {@code test} profiles use Caffeine.</li>
 *   <li>The {@code dist} profile requests Redis. If no Redis is configured
 *       ({@code spring.data.redis.host} or {@code spring.data.redis.url}), the application starts
 *       with Caffeine and logs a warning. If Redis is configured but unreachable, the application
 *       starts with Redis, warns, and every cached read falls back to the database (see
 *       {@link CacheErrorLogger}) until Redis recovers.</li>
 * </ul>
 *
 * <p>Every cache is bounded (size or TTL), so a missed invalidation is corrected after at most
 * the TTL. Caches are declared by name here; services reference them with {@code @Cacheable} and
 * {@code @CacheEvict}. Redis values are stored as JSON with a typed serializer per cache (no
 * polymorphic typing), so each cache declares its value type.
 */
@Slf4j
@Configuration
@EnableCaching
public class CacheConfig {

    /** System parameters by code. */
    public static final String PARAMETERS = "parameters";

    /** Report definitions by report id. */
    public static final String REPORT_DEFINITIONS = "reportDefinitions";

    /** Parsed and validated report definitions by report id. */
    public static final String REPORT_DEFINITION_DOCUMENTS = "reportDefinitionDocuments";

    /** Declared caches and the type of the values each one holds (needed to deserialize from Redis). */
    private static final Map<String, Class<?>> CACHE_VALUE_TYPES = Map.of(
            PARAMETERS, ParameterDTO.class,
            REPORT_DEFINITIONS, ReportDefinitionDTO.class,
            REPORT_DEFINITION_DOCUMENTS, ReportDefinitionDocument.class);

    private static final JsonMapper REDIS_MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    @Bean
    public CacheManager cacheManager(CacheProperties properties, Environment environment,
            ObjectProvider<RedisConnectionFactory> redisConnectionFactory) {
        if (!properties.isEnabled()) {
            log.info("Caches are disabled (template.cache.enabled=false): all reads hit the database");
            return new NoOpCacheManager();
        }
        if (properties.getType() == CacheProperties.Type.REDIS) {
            RedisConnectionFactory factory = redisConnectionFactory.getIfAvailable();
            if (factory != null && isRedisConfigured(environment)) {
                return redisCacheManager(properties, factory);
            }
            log.warn("Cache type 'redis' requested but no Redis is configured (spring.data.redis.host or"
                    + " spring.data.redis.url). Falling back to the local Caffeine cache: entries are not"
                    + " shared between cluster nodes and invalidations only reach the local node.");
        }
        return caffeineCacheManager(properties);
    }

    /**
     * Fails fast when Redis is down: commands are rejected immediately instead of being queued
     * until the command timeout, so a Redis outage does not slow every request.
     */
    @Bean
    public LettuceClientOptionsBuilderCustomizer redisFailFastCustomizer() {
        return builder -> builder.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
    }

    private static boolean isRedisConfigured(Environment environment) {
        return StringUtils.hasText(environment.getProperty("spring.data.redis.host"))
                || StringUtils.hasText(environment.getProperty("spring.data.redis.url"));
    }

    private static CacheManager caffeineCacheManager(CacheProperties properties) {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCacheSpecification(properties.getDefaultSpec());
        for (String name : CACHE_VALUE_TYPES.keySet()) {
            String spec = properties.getSpecs().getOrDefault(name, properties.getDefaultSpec());
            manager.registerCustomCache(name, Caffeine.from(spec).build());
        }
        log.info("Using the local Caffeine cache for {}", CACHE_VALUE_TYPES.keySet());
        return manager;
    }

    private static CacheManager redisCacheManager(CacheProperties properties, RedisConnectionFactory factory) {
        CacheProperties.Redis redis = properties.getRedis();
        Map<String, RedisCacheConfiguration> configurations = new LinkedHashMap<>();
        CACHE_VALUE_TYPES.forEach((name, valueType) -> {
            Duration ttl = redis.getTtls().getOrDefault(name, redis.getDefaultTtl());
            configurations.put(name, redisConfiguration(redis.getKeyPrefix(), ttl, valueType));
        });
        RedisCacheManager manager = RedisCacheManager.builder(factory)
                .cacheDefaults(redisConfiguration(redis.getKeyPrefix(), redis.getDefaultTtl(), Object.class))
                .withInitialCacheConfigurations(configurations)
                .enableStatistics()
                .build();
        checkRedisReachable(factory);
        log.info("Using the shared Redis cache for {} (key prefix '{}')", CACHE_VALUE_TYPES.keySet(),
                redis.getKeyPrefix());
        return manager;
    }

    private static <T> RedisCacheConfiguration redisConfiguration(String keyPrefix, Duration ttl,
            Class<T> valueType) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .prefixCacheNameWith(keyPrefix)
                .disableCachingNullValues()
                .serializeKeysWith(SerializationPair.fromSerializer(StringRedisSerializer.UTF_8))
                .serializeValuesWith(SerializationPair.fromSerializer(redisValueSerializer(valueType)));
    }

    /** JSON serializer for the values of a Redis cache; typed, so no polymorphic deserialization. */
    static <T> JacksonJsonRedisSerializer<T> redisValueSerializer(Class<T> valueType) {
        return new JacksonJsonRedisSerializer<>(REDIS_MAPPER, valueType);
    }

    /** Warns (never fails) when Redis cannot be reached at startup. */
    private static void checkRedisReachable(RedisConnectionFactory factory) {
        try (RedisConnection connection = factory.getConnection()) {
            connection.ping();
        } catch (RuntimeException e) {
            log.warn("Redis cache is configured but not reachable at startup ({}). The application will"
                    + " start and read from the database until Redis is available.", e.toString());
        }
    }
}
