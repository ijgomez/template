package org.myorganization.template.core.config;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
/**
 * JMX viewer settings ({@code template.jmx-viewer.*}).
 */
@Getter
@Setter
@ToString
@Validated
@Component
@ConfigurationProperties(prefix = "template.jmx-viewer")
public class JmxViewerProperties {
    /** Maximum length, in characters, of a text value; longer values are cut and flagged as truncated. */
    @Min(1)
    private int maxValueLength = 10_000;
    /** Maximum number of items returned per collection, map or table; extra items are discarded and flagged as truncated. */
    @Min(1)
    private int maxCollectionItems = 500;
    /** Maximum nesting depth when converting values; deeper values are replaced by {@code ...} and flagged as truncated. */
    @Min(1)
    private int maxDepth = 6;
    /** Attribute-name fragments (case-insensitive substring match) whose values are masked. */
    @NotNull
    @NotEmpty
    private List<String> sensitivePatterns = new ArrayList<>(List.of("password", "secret", "token", "credential", "key"));
}
