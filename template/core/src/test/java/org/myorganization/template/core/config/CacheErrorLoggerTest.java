package org.myorganization.template.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class CacheErrorLoggerTest {

    private final AtomicLong clock = new AtomicLong();
    private final CacheErrorLogger handler = new CacheErrorLogger(Duration.ofSeconds(60), clock::get);
    private final Cache cache = mock(Cache.class);
    private final RuntimeException failure = new IllegalStateException("redis down");
    private ListAppender<ILoggingEvent> appender;
    private Logger logger;
    private Level previousLevel;

    @BeforeEach
    void setUp() {
        when(cache.getName()).thenReturn("parameters");
        logger = (Logger) LoggerFactory.getLogger(CacheErrorLogger.class);
        previousLevel = logger.getLevel();
        logger.setLevel(Level.WARN);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        logger.setLevel(previousLevel);
    }

    @Test
    void should_swallowErrors_when_cacheFails() {
        assertThatCode(() -> {
            handler.handleCacheGetError(failure, cache, "k");
            handler.handleCachePutError(failure, cache, "k", "v");
            handler.handleCacheEvictError(failure, cache, "k");
            handler.handleCacheClearError(failure, cache);
        }).doesNotThrowAnyException();
    }

    @Test
    void should_warnOncePerInterval_when_errorsRepeat() {
        // given / when
        handler.handleCacheGetError(failure, cache, "k");
        handler.handleCacheGetError(failure, cache, "k");
        handler.handleCacheGetError(failure, cache, "k");

        // then
        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.get(0).getLevel()).isEqualTo(Level.WARN);
        assertThat(appender.list.get(0).getFormattedMessage()).contains("parameters", "redis down");
    }

    @Test
    void should_warnAgainWithSuppressedCount_when_intervalElapsed() {
        // given
        handler.handleCacheGetError(failure, cache, "k");
        handler.handleCacheGetError(failure, cache, "k");
        handler.handleCacheGetError(failure, cache, "k");

        // when
        clock.addAndGet(Duration.ofSeconds(61).toNanos());
        handler.handleCacheGetError(failure, cache, "k");

        // then
        assertThat(appender.list).hasSize(2);
        assertThat(appender.list.get(1).getFormattedMessage()).contains("2 similar errors suppressed");
    }
}
