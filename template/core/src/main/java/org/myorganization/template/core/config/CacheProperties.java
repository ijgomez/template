package org.myorganization.template.core.config;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Application cache settings ({@code template.cache.*}).
 *
 * <p>The cache provider is chosen by {@link #type}: {@link Type#CAFFEINE} (local to each node,
 * default; used by the {@code local} and {@code test} profiles) or {@link Type#REDIS} (shared by
 * all nodes; used by the {@code dist} profile). When {@code REDIS} is requested but no Redis is
 * configured ({@code spring.data.redis.host}), the application starts with Caffeine and logs a
 * warning.
 */
@Getter
@Setter
@ToString
@Validated
@Component
@ConfigurationProperties(prefix = "template.cache")
public class CacheProperties {

    /** Cache provider. */
    public enum Type {
        /** Local in-memory cache, one per node. */
        CAFFEINE,
        /** Distributed cache shared by all nodes. */
        REDIS
    }

    /** Enables the caches. When {@code false} every cache is a no-op and all reads hit the database. */
    private boolean enabled = true;

    /** Cache provider requested. */
    @NotNull
    private Type type = Type.CAFFEINE;

    /** Caffeine spec applied to every cache without its own entry in {@link #specs}. */
    @NotBlank
    private String defaultSpec = "maximumSize=500,expireAfterWrite=60s,recordStats";

    /** Caffeine spec by cache name (e.g. {@code parameters}), overriding {@link #defaultSpec}. */
    private Map<String, String> specs = new LinkedHashMap<>();

    /** Redis-specific settings (only used when {@link #type} is {@link Type#REDIS}). */
    @Valid
    private Redis redis = new Redis();

    /** Redis cache settings. */
    @Getter
    @Setter
    @ToString
    public static class Redis {

        /** Time to live of every entry without its own value in {@link #ttls}. */
        @NotNull
        private Duration defaultTtl = Duration.ofSeconds(60);

        /** Time to live by cache name, overriding {@link #defaultTtl}. */
        private Map<String, Duration> ttls = new LinkedHashMap<>();

        /** Prefix of every key, so the Redis instance can be shared with other applications. */
        @NotBlank
        private String keyPrefix = "template:cache:";
    }
}
