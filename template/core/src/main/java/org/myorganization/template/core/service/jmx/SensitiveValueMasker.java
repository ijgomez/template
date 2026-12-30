package org.myorganization.template.core.service.jmx;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Decides whether an MBean attribute name or a composite key is sensitive.
 * <p>
 * Pure class: the comparison is a case-insensitive substring match against the configured
 * patterns (see {@code JmxViewerProperties#getSensitivePatterns()}).
 */
public final class SensitiveValueMasker {

    /** Value that replaces the real value of a sensitive attribute. */
    public static final String MASK = "******";

    private final List<String> patterns;

    /**
     * @param patterns sensitive patterns; null or blank entries are ignored
     */
    public SensitiveValueMasker(List<String> patterns) {
        this.patterns = patterns == null ? List.of() : patterns.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .map(p -> p.toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    }

    /**
     * Indicates whether the name contains any sensitive pattern, ignoring case.
     *
     * @param name attribute name or composite key; a null name is not sensitive
     * @return true if the name matches a pattern
     */
    public boolean isSensitive(String name) {
        if (name == null || patterns.isEmpty()) {
            return false;
        }
        final String lower = name.toLowerCase(Locale.ROOT);
        for (String pattern : patterns) {
            if (lower.contains(pattern)) {
                return true;
            }
        }
        return false;
    }
}
