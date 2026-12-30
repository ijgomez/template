package org.myorganization.template.core.config;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the {@link CacheErrorLogger} as the error handler of the cache abstraction. Kept apart
 * from {@link CacheConfig} so the configurer has no dependencies and is created early without
 * pulling the cache manager with it.
 */
@Configuration
public class CacheErrorHandlingConfig implements CachingConfigurer {

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorLogger();
    }
}
