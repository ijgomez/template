package org.myorganization.template.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.repository.ParameterRepository;
import org.myorganization.template.core.service.ParameterService;
import org.myorganization.template.domain.entity.Parameter;
import org.myorganization.template.domain.enums.ParameterType;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.cache.RedisCacheManager;

/** Redis configured but down: the application keeps working against the database. */
class CacheRedisFallbackTest {

    private AnnotationConfigApplicationContext context;

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void should_readFromDatabase_when_redisIsDown() throws IOException {
        // given: a port nobody listens on
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        ParameterRepository repository = mock(ParameterRepository.class);
        Parameter parameter = new Parameter();
        parameter.setId(1L);
        parameter.setCode("MAX_ITEMS");
        parameter.setValue("10");
        parameter.setType(ParameterType.STRING);
        when(repository.findByCode("MAX_ITEMS")).thenReturn(Optional.of(parameter));

        // when: the application starts and reads twice
        context = RedisTestSupport.node("localhost", closedPort, repository);
        ParameterService service = context.getBean(ParameterService.class);
        String first = service.findByCode("MAX_ITEMS").value();
        String second = service.findByCode("MAX_ITEMS").value();

        // then: it started with Redis, did not fail, and every read went to the database
        assertThat(context.getBean(CacheManager.class)).isInstanceOf(RedisCacheManager.class);
        assertThat(first).isEqualTo("10");
        assertThat(second).isEqualTo("10");
        verify(repository, times(2)).findByCode("MAX_ITEMS");
    }
}
