package org.myorganization.template.webapp.config;

import org.springframework.data.jpa.repository.query.DeclaredQuery;
import org.springframework.data.jpa.repository.query.QueryEnhancerFactories;
import org.springframework.data.jpa.repository.query.QueryEnhancerFactory;
import org.springframework.data.jpa.repository.query.QueryEnhancerSelector;

/**
 * Keeps the regex based enhancer for native {@code @Query} methods.
 *
 * <p>Spring Data JPA parses native queries with JSqlParser when it is on the classpath. The
 * report engine adds it to validate report queries, and it rejects the Hibernate placeholder
 * {@code {h-schema}} used by native repository queries, which would stop the application from
 * starting. JPQL queries keep the default selection.
 */
public class NativeQueryEnhancerSelector implements QueryEnhancerSelector {

    @Override
    public QueryEnhancerFactory select(DeclaredQuery query) {
        if (query.isNative()) {
            return QueryEnhancerFactories.fallback();
        }
        return QueryEnhancerSelector.DEFAULT_SELECTOR.select(query);
    }
}
