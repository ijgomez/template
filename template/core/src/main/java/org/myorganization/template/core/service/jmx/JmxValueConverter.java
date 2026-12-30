package org.myorganization.template.core.service.jmx;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.management.openmbean.CompositeData;
import javax.management.openmbean.TabularData;

import org.myorganization.template.core.config.JmxViewerProperties;
import org.springframework.stereotype.Component;

/**
 * Converts raw MBean attribute values into a JSON-serializable tree
 * ({@code String}, finite {@code Number}, {@code Boolean}, {@code null}, {@code List} and
 * {@code Map} with {@code String} keys).
 * <p>
 * Applies the length, item and depth limits of {@link JmxViewerProperties} and masks the values
 * of sensitive attribute names or keys at any nesting level.
 */
@Component
public class JmxValueConverter {

    /** Text that replaces a value nested deeper than the maximum depth. */
    static final String DEPTH_MARKER = "...";

    /**
     * Result of a conversion.
     *
     * @param json      JSON-serializable tree
     * @param truncated true if any text, collection or depth limit was applied
     * @param masked    true if any value was replaced by the mask
     */
    public record ConvertedValue(Object json, boolean truncated, boolean masked) {
    }

    /** Mutable flags shared along one conversion. */
    private static final class State {
        private boolean truncated;
        private boolean masked;
    }

    private final JmxViewerProperties properties;
    private final SensitiveValueMasker masker;

    public JmxValueConverter(JmxViewerProperties properties, SensitiveValueMasker masker) {
        this.properties = properties;
        this.masker = masker;
    }

    /**
     * Converts an attribute value.
     *
     * @param attributeName attribute name; if sensitive the value is replaced by the mask
     * @param value         raw value, may be null
     * @return converted value with its truncated and masked flags
     */
    public ConvertedValue convert(String attributeName, Object value) {
        if (masker.isSensitive(attributeName)) {
            return new ConvertedValue(SensitiveValueMasker.MASK, false, true);
        }
        final State state = new State();
        final Object json = convertValue(value, 0, state);
        return new ConvertedValue(json, state.truncated, state.masked);
    }

    private Object convertValue(Object value, int depth, State state) {
        if (value == null) {
            return null;
        }
        if (depth > properties.getMaxDepth()) {
            state.truncated = true;
            return DEPTH_MARKER;
        }
        if (value instanceof String s) {
            return cut(s, state);
        }
        if (value instanceof Boolean) {
            return value;
        }
        if (value instanceof Number n) {
            return convertNumber(n, state);
        }
        if (value instanceof Character c) {
            return c.toString();
        }
        if (value instanceof Date d) {
            return DateTimeFormatter.ISO_INSTANT.format(d.toInstant());
        }
        if (value instanceof TemporalAccessor t) {
            return convertTemporal(t, state);
        }
        if (value instanceof Enum<?> e) {
            return e.name();
        }
        if (value instanceof CompositeData cd) {
            return convertComposite(cd, depth, state);
        }
        if (value instanceof TabularData td) {
            return convertCollection(td.values(), depth, state);
        }
        if (value instanceof Map<?, ?> m) {
            return convertMap(m, depth, state);
        }
        if (value instanceof Collection<?> c) {
            return convertCollection(c, depth, state);
        }
        if (value.getClass().isArray()) {
            return convertArray(value, depth, state);
        }
        return safeToString(value, state);
    }

    private Object convertNumber(Number n, State state) {
        if (n instanceof Double || n instanceof Float) {
            final double d = n.doubleValue();
            return Double.isNaN(d) || Double.isInfinite(d) ? n.toString() : n;
        }
        if (n instanceof Byte || n instanceof Short || n instanceof Integer || n instanceof Long
                || n instanceof BigInteger || n instanceof BigDecimal) {
            return n;
        }
        return safeToString(n, state);
    }

    private Object convertTemporal(TemporalAccessor t, State state) {
        try {
            if (t instanceof LocalDateTime ldt) {
                return DateTimeFormatter.ISO_INSTANT.format(ldt.toInstant(ZoneOffset.UTC));
            }
            return DateTimeFormatter.ISO_INSTANT.format(Instant.from(t));
        } catch (DateTimeException e) {
            return safeToString(t, state);
        }
    }

    private Map<String, Object> convertComposite(CompositeData cd, int depth, State state) {
        final Map<String, Object> result = new LinkedHashMap<>();
        int count = 0;
        for (String key : cd.getCompositeType().keySet()) {
            if (count >= properties.getMaxCollectionItems()) {
                state.truncated = true;
                break;
            }
            result.put(key, convertEntry(key, cd.get(key), depth, state));
            count++;
        }
        return result;
    }

    private Map<String, Object> convertMap(Map<?, ?> map, int depth, State state) {
        final Map<String, Object> result = new LinkedHashMap<>();
        int count = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (count >= properties.getMaxCollectionItems()) {
                state.truncated = true;
                break;
            }
            final String key = cut(String.valueOf(entry.getKey()), state);
            result.put(key, convertEntry(key, entry.getValue(), depth, state));
            count++;
        }
        return result;
    }

    private Object convertEntry(String key, Object value, int depth, State state) {
        if (masker.isSensitive(key)) {
            state.masked = true;
            return SensitiveValueMasker.MASK;
        }
        return convertValue(value, depth + 1, state);
    }

    private List<Object> convertCollection(Collection<?> collection, int depth, State state) {
        final List<Object> result = new ArrayList<>();
        for (Object item : collection) {
            if (result.size() >= properties.getMaxCollectionItems()) {
                state.truncated = true;
                break;
            }
            result.add(convertValue(item, depth + 1, state));
        }
        return result;
    }

    private List<Object> convertArray(Object array, int depth, State state) {
        final int length = Array.getLength(array);
        final int limit = Math.min(length, properties.getMaxCollectionItems());
        final List<Object> result = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            result.add(convertValue(Array.get(array, i), depth + 1, state));
        }
        if (length > limit) {
            state.truncated = true;
        }
        return result;
    }

    private String safeToString(Object value, State state) {
        String text;
        try {
            text = String.valueOf(value);
        } catch (RuntimeException e) {
            text = value.getClass().getName();
        }
        return cut(text, state);
    }

    private String cut(String text, State state) {
        final int max = properties.getMaxValueLength();
        if (text.length() > max) {
            state.truncated = true;
            return text.substring(0, max);
        }
        return text;
    }
}
