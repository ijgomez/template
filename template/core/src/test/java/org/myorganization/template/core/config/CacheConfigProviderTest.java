package org.myorganization.template.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnectionFactory;

/** Provider selection: Caffeine by default, Redis when requested and configured, fallback otherwise. */
class CacheConfigProviderTest {

    private AnnotationConfigApplicationContext context;

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void should_useCaffeine_when_typeIsCaffeineEvenIfRedisIsConfigured() {
        // given / when
        CacheManager manager = start(CacheProperties.Type.CAFFEINE, true, mock(RedisConnectionFactory.class));

        // then
        assertThat(manager).isInstanceOf(CaffeineCacheManager.class);
    }

    @Test
    void should_fallBackToCaffeine_when_redisRequestedButNotConfigured() {
        // given / when
        CacheManager manager = start(CacheProperties.Type.REDIS, false, mock(RedisConnectionFactory.class));

        // then
        assertThat(manager).isInstanceOf(CaffeineCacheManager.class);
        assertThat(manager.getCacheNames())
                .contains(CacheConfig.PARAMETERS, CacheConfig.REPORT_DEFINITIONS,
                        CacheConfig.REPORT_DEFINITION_DOCUMENTS);
    }

    @Test
    void should_useRedis_when_redisRequestedAndConfigured() {
        // given / when
        CacheManager manager = start(CacheProperties.Type.REDIS, true, mock(RedisConnectionFactory.class));

        // then
        assertThat(manager).isInstanceOf(RedisCacheManager.class);
        assertThat(manager.getCacheNames())
                .contains(CacheConfig.PARAMETERS, CacheConfig.REPORT_DEFINITIONS,
                        CacheConfig.REPORT_DEFINITION_DOCUMENTS);
    }

    @Test
    void should_startWithRedis_when_redisIsConfiguredButUnreachable() {
        // given
        RedisConnectionFactory factory = mock(RedisConnectionFactory.class);
        when(factory.getConnection()).thenThrow(new RedisConnectionFailureException("connection refused"));

        // when
        CacheManager manager = start(CacheProperties.Type.REDIS, true, factory);

        // then
        assertThat(manager).isInstanceOf(RedisCacheManager.class);
    }

    private CacheManager start(CacheProperties.Type type, boolean redisHostConfigured,
            RedisConnectionFactory factory) {
        context = new AnnotationConfigApplicationContext();
        if (redisHostConfigured) {
            context.getEnvironment().getPropertySources()
                    .addFirst(new MapPropertySource("test", Map.of("spring.data.redis.host", "redis")));
        }
        CacheProperties properties = new CacheProperties();
        properties.setType(type);
        context.registerBean(CacheProperties.class, () -> properties);
        context.registerBean(RedisConnectionFactory.class, () -> factory);
        context.register(CacheConfig.class);
        context.refresh();
        return context.getBean(CacheManager.class);
    }
}
