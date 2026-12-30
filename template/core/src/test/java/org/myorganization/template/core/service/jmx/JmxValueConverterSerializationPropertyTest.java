package org.myorganization.template.core.service.jmx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.management.openmbean.CompositeData;
import javax.management.openmbean.CompositeDataSupport;
import javax.management.openmbean.CompositeType;
import javax.management.openmbean.OpenDataException;
import javax.management.openmbean.OpenType;
import javax.management.openmbean.SimpleType;
import javax.management.openmbean.TabularData;
import javax.management.openmbean.TabularDataSupport;
import javax.management.openmbean.TabularType;

import org.myorganization.template.core.config.JmxViewerProperties;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import tools.jackson.databind.json.JsonMapper;

/**
 * Property-based test for {@link JmxValueConverter}.
 *
 * <p><b>Property 3: La conversión produce siempre JSON serializable.</b></p>
 *
 * <p><b>Validates: Requirements 5.1</b></p>
 *
 * <p>For any generated value (primitives, String, Date, Enum, arrays, collections, Map,
 * CompositeData, TabularData, arbitrary objects and nestings of them), the converter returns a tree
 * made only of String, finite Number, Boolean, null, List and Map with String keys, and Jackson
 * serializes it without error.</p>
 */
class JmxValueConverterSerializationPropertyTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final CompositeType COMPOSITE_TYPE = compositeType();
    private static final TabularType TABULAR_TYPE = tabularType();

    private enum Color { RED, GREEN }

    /** Object whose toString fails. */
    private static final class Hostile {
        @Override
        public String toString() {
            throw new IllegalStateException("boom");
        }
    }

    /** Arbitrary object with the default toString. */
    private static final class Plain {
    }

    @Property(tries = 200)
    void convert_alwaysReturnsJsonSerializableTree(@ForAll("anyValue") Object value,
            @ForAll("attributeNames") String attributeName,
            @ForAll("limits") int[] limits) {
        // given
        final JmxViewerProperties properties = new JmxViewerProperties();
        properties.setMaxDepth(limits[0]);
        properties.setMaxCollectionItems(limits[1]);
        properties.setMaxValueLength(limits[2]);
        final JmxValueConverter converter = new JmxValueConverter(properties,
                new SensitiveValueMasker(properties.getSensitivePatterns()));

        // when
        final JmxValueConverter.ConvertedValue result = converter.convert(attributeName, value);

        // then
        assertThat(isJsonTree(result.json())).as("tree of %s", result.json()).isTrue();
        assertThatCode(() -> MAPPER.writeValueAsString(result.json())).doesNotThrowAnyException();
    }

    private static boolean isJsonTree(Object node) {
        if (node == null || node instanceof String || node instanceof Boolean) {
            return true;
        }
        if (node instanceof Number n) {
            return !(n instanceof Double || n instanceof Float) || Double.isFinite(n.doubleValue());
        }
        if (node instanceof List<?> list) {
            return list.stream().allMatch(JmxValueConverterSerializationPropertyTest::isJsonTree);
        }
        if (node instanceof Map<?, ?> map) {
            return map.entrySet().stream()
                    .allMatch(e -> e.getKey() instanceof String && isJsonTree(e.getValue()));
        }
        return false;
    }

    @Provide
    Arbitrary<String> attributeNames() {
        return Arbitraries.of("HeapMemoryUsage", "Name", "Uptime", "dbPassword", "apiKey", "Token");
    }

    @Provide
    Arbitrary<int[]> limits() {
        return Arbitraries.integers().between(1, 6).flatMap(depth ->
                Arbitraries.integers().between(1, 5).flatMap(items ->
                        Arbitraries.integers().between(1, 30).map(len -> new int[] { depth, items, len })));
    }

    @Provide
    Arbitrary<Object> anyValue() {
        return Arbitraries.recursive(this::leaf, this::container, 1, 3);
    }

    private Arbitrary<Object> leaf() {
        final Arbitrary<Object> numbers = Arbitraries.oneOf(
                Arbitraries.bytes().map(v -> (Object) v),
                Arbitraries.shorts().map(v -> (Object) v),
                Arbitraries.integers().map(v -> (Object) v),
                Arbitraries.longs().map(v -> (Object) v),
                Arbitraries.doubles().map(v -> (Object) v),
                Arbitraries.floats().map(v -> (Object) v),
                Arbitraries.bigIntegers().map(v -> (Object) v),
                Arbitraries.bigDecimals().map(v -> (Object) v),
                Arbitraries.of(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                        Float.NaN, Float.POSITIVE_INFINITY));
        final Arbitrary<Object> others = Arbitraries.oneOf(
                Arbitraries.strings().map(v -> (Object) v),
                Arbitraries.strings().ofMinLength(40).ofMaxLength(80).map(v -> (Object) v),
                Arbitraries.of(true, false).map(v -> (Object) v),
                Arbitraries.chars().map(v -> (Object) v),
                Arbitraries.of(Color.values()).map(v -> (Object) v),
                Arbitraries.longs().between(-62_000_000_000L, 253_000_000_000L)
                        .map(v -> (Object) new Date(v * 1000)),
                Arbitraries.longs().between(0, 4_000_000_000L)
                        .map(v -> (Object) Instant.ofEpochSecond(v)),
                Arbitraries.longs().between(0, 4_000_000_000L)
                        .map(v -> (Object) LocalDateTime.ofEpochSecond(v, 0, ZoneOffset.UTC)),
                Arbitraries.of(TimeUnit.values()).map(v -> (Object) v),
                Arbitraries.just((Object) null),
                Arbitraries.of(new Plain(), new Hostile(), new StringBuilder("sb"),
                        new java.util.concurrent.atomic.AtomicLong(7),
                        new java.util.concurrent.atomic.AtomicInteger(3),
                        new Object[0]).map(v -> v),
                Arbitraries.integers().map(JmxValueConverterSerializationPropertyTest::composite),
                Arbitraries.integers().between(0, 4).map(JmxValueConverterSerializationPropertyTest::tabular));
        return Arbitraries.oneOf(numbers, others);
    }

    private Arbitrary<Object> container(Arbitrary<Object> inner) {
        final Arbitrary<Object> lists = inner.list().ofMaxSize(8).map(l -> (Object) l);
        final Arbitrary<Object> sets = inner.list().ofMaxSize(8)
                .map(l -> (Object) new java.util.LinkedHashSet<>(l));
        final Arbitrary<Object> objectArrays = inner.list().ofMaxSize(8).map(l -> (Object) l.toArray());
        final Arbitrary<Object> intArrays = Arbitraries.integers().array(int[].class).ofMaxSize(8)
                .map(a -> (Object) a);
        final Arbitrary<Object> maps = Arbitraries.maps(
                Arbitraries.oneOf(
                        Arbitraries.strings().ofMaxLength(10).map(k -> (Object) k),
                        Arbitraries.of("password", "Secret", "name"),
                        Arbitraries.integers().map(k -> (Object) k)),
                inner).ofMaxSize(8).map(m -> (Object) new LinkedHashMap<>(m));
        return Arbitraries.oneOf(lists, sets, objectArrays, intArrays, maps);
    }

    private static CompositeType compositeType() {
        try {
            return new CompositeType("Composite", "composite", new String[] { "name", "count" },
                    new String[] { "name", "count" },
                    new OpenType<?>[] { SimpleType.STRING, SimpleType.INTEGER });
        } catch (OpenDataException e) {
            throw new IllegalStateException(e);
        }
    }

    private static TabularType tabularType() {
        try {
            return new TabularType("Tabular", "tabular", COMPOSITE_TYPE, new String[] { "count" });
        } catch (OpenDataException e) {
            throw new IllegalStateException(e);
        }
    }

    private static CompositeData composite(int count) {
        try {
            return new CompositeDataSupport(COMPOSITE_TYPE, new String[] { "name", "count" },
                    new Object[] { "n" + count, count });
        } catch (OpenDataException e) {
            throw new IllegalStateException(e);
        }
    }

    private static TabularData tabular(int rows) {
        final TabularDataSupport table = new TabularDataSupport(TABULAR_TYPE);
        for (int i = 0; i < rows; i++) {
            table.put(composite(i));
        }
        return table;
    }
}
