package org.myorganization.template.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.repository.ParameterRepository;
import org.myorganization.template.core.service.ParameterService;
import org.myorganization.template.domain.entity.Parameter;
import org.myorganization.template.domain.enums.ParameterType;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Two simulated cluster nodes sharing a real Redis (Testcontainers): a value cached by one node is
 * served to the other, and an invalidation on one node reaches the other.
 *
 * <p>Skipped when Docker is not available.
 */
@Testcontainers(disabledWithoutDocker = true)
class RedisCacheIT {

    @Container
    @SuppressWarnings("resource") // Testcontainers manages the lifecycle through @Container
    static final GenericContainer<?> redis = new GenericContainer<>("redis:8.0-alpine").withExposedPorts(6379);

    private ParameterRepository repositoryA;
    private ParameterRepository repositoryB;
    private AnnotationConfigApplicationContext nodeA;
    private AnnotationConfigApplicationContext nodeB;

    @BeforeEach
    void setUp() {
        repositoryA = repository();
        repositoryB = repository();
        nodeA = RedisTestSupport.node(redis.getHost(), redis.getMappedPort(6379), repositoryA);
        nodeB = RedisTestSupport.node(redis.getHost(), redis.getMappedPort(6379), repositoryB);
    }

    @AfterEach
    void tearDown() {
        StringRedisTemplate template = new StringRedisTemplate(nodeA.getBean(RedisConnectionFactory.class));
        template.getConnectionFactory().getConnection().serverCommands().flushAll();
        nodeA.close();
        nodeB.close();
    }

    @Test
    void should_shareCachedValue_when_otherNodeReadsSameKey() {
        // given
        ParameterService serviceA = nodeA.getBean(ParameterService.class);
        ParameterService serviceB = nodeB.getBean(ParameterService.class);

        // when
        serviceA.findByCode("MAX_ITEMS");
        String valueSeenByB = serviceB.findByCode("MAX_ITEMS").value();

        // then
        assertThat(valueSeenByB).isEqualTo("10");
        verify(repositoryA, times(1)).findByCode("MAX_ITEMS");
        verify(repositoryB, times(0)).findByCode("MAX_ITEMS");
    }

    @Test
    void should_invalidateOtherNode_when_parameterDeleted() {
        // given
        ParameterService serviceA = nodeA.getBean(ParameterService.class);
        ParameterService serviceB = nodeB.getBean(ParameterService.class);
        serviceA.findByCode("MAX_ITEMS");
        serviceB.findByCode("MAX_ITEMS");

        // when
        serviceA.delete("MAX_ITEMS");
        serviceB.findByCode("MAX_ITEMS");

        // then: node B had to go to the database again
        verify(repositoryB, times(1)).findByCode("MAX_ITEMS");
    }

    @Test
    void should_storeEntryWithPrefixAndTtl_when_cached() {
        // given
        ParameterService serviceA = nodeA.getBean(ParameterService.class);
        StringRedisTemplate template = new StringRedisTemplate(nodeA.getBean(RedisConnectionFactory.class));

        // when
        serviceA.findByCode("MAX_ITEMS");

        // then
        Set<String> keys = template.keys("template:cache:parameters::*");
        assertThat(keys).containsExactly("template:cache:parameters::MAX_ITEMS");
        assertThat(template.getExpire("template:cache:parameters::MAX_ITEMS")).isBetween(1L, 60L);
    }

    private static ParameterRepository repository() {
        ParameterRepository repository = mock(ParameterRepository.class);
        Parameter parameter = new Parameter();
        parameter.setId(1L);
        parameter.setCode("MAX_ITEMS");
        parameter.setValue("10");
        parameter.setType(ParameterType.STRING);
        when(repository.findByCode("MAX_ITEMS")).thenReturn(Optional.of(parameter));
        return repository;
    }
}
