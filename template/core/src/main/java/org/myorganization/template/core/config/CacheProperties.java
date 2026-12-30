package org.myorganization.template.core.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Application cache settings ({@code template.cache.*}).
 *
 * <p>Caches are local to each node (Caffeine). They must only hold data that tolerates being
 * stale for up to the configured TTL on other cluster nodes.
 */
@Getter
@Setter
@ToString
@Validated
@Component
@ConfigurationProperties(prefix = "template.cache")
public class CacheProperties {

    /** Enables the caches. When {@code false} every cache is a no-op and all reads hit the database. */
    private boolean enabled = true;

    /** Caffeine spec applied to every cache without its own entry in {@link #specs}. */
    @NotBlank
    private String defaultSpec = "maximumSize=500,expireAfterWrite=60s,recordStats";

    /** Caffeine spec by cache name (e.g. {@code parameters}), overriding {@link #defaultSpec}. */
    private Map<String, String> specs = new LinkedHashMap<>();
}
