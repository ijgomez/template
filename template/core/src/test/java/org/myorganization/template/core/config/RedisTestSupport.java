package org.myorganization.template.core.config;

import java.time.Duration;
import java.util.Map;

import org.myorganization.template.core.repository.ParameterRepository;
import org.myorganization.template.core.service.ParameterService;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;

/** Builds application contexts that simulate a cluster node using the Redis cache. */
final class RedisTestSupport {

    private RedisTestSupport() {
    }

    /** A node with the cache configured against Redis at {@code host:port} and the given repository. */
    static AnnotationConfigApplicationContext node(String host, int port, ParameterRepository repository) {
        LettuceClientConfiguration clientConfiguration = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(500))
                .clientOptions(ClientOptions.builder()
                        .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                        .socketOptions(SocketOptions.builder().connectTimeout(Duration.ofMillis(500)).build())
                        .build())
                .build();
        LettuceConnectionFactory factory =
                new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port), clientConfiguration);

        CacheProperties properties = new CacheProperties();
        properties.setType(CacheProperties.Type.REDIS);

        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("test", Map.of("spring.data.redis.host", host)));
        context.registerBean(CacheProperties.class, () -> properties);
        context.registerBean(RedisConnectionFactory.class, () -> factory);
        context.registerBean(ParameterRepository.class, () -> repository);
        context.register(CacheConfig.class, CacheErrorHandlingConfig.class, ParameterService.class);
        context.refresh();
        return context;
    }
}
