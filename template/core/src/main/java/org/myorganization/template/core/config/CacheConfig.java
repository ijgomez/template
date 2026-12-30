package org.myorganization.template.core.config;

import java.util.List;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * Cache configuration: Spring cache abstraction backed by Caffeine.
 *
 * <p>Every cache is bounded (size) and expires (TTL), so a missed invalidation is corrected
 * after at most the TTL, including on the other cluster nodes. Caches are declared by name here;
 * services reference them with {@code @Cacheable} / {@code @CacheEvict}.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    /** System parameters by code. */
    public static final String PARAMETERS = "parameters";

    /** Report definitions by report id. */
    public static final String REPORT_DEFINITIONS = "reportDefinitions";

    /** Parsed and validated report definitions by report id. */
    public static final String REPORT_DEFINITION_DOCUMENTS = "reportDefinitionDocuments";

    private static final List<String> CACHE_NAMES =
            List.of(PARAMETERS, REPORT_DEFINITIONS, REPORT_DEFINITION_DOCUMENTS);

    @Bean
    public CacheManager cacheManager(CacheProperties properties) {
        if (!properties.isEnabled()) {
            return new NoOpCacheManager();
        }
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCacheSpecification(properties.getDefaultSpec());
        for (String name : CACHE_NAMES) {
            String spec = properties.getSpecs().getOrDefault(name, properties.getDefaultSpec());
            manager.registerCustomCache(name, Caffeine.from(spec).build());
        }
        return manager;
    }
}
