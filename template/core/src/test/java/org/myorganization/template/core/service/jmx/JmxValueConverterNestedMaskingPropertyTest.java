package org.myorganization.template.core.service.jmx;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import javax.management.openmbean.CompositeData;
import javax.management.openmbean.CompositeDataSupport;
import javax.management.openmbean.CompositeType;
import javax.management.openmbean.OpenDataException;
import javax.management.openmbean.OpenType;
import javax.management.openmbean.SimpleType;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.myorganization.template.core.config.JmxViewerProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 8: Enmascarado de claves sensibles anidadas.
 *
 * <p><b>Validates: Requirements 6.3</b></p>
 */
class JmxValueConverterNestedMaskingPropertyTest {

    private static final List<String> PATTERNS = List.of("password", "secret", "token");

    /** Generated input, its type (for CompositeData) and the expected converted tree. */
    private record Node(Object input, OpenType<?> type, Object expected, boolean hasMasked) {
    }

    @Property(tries = 100)
    void sensitiveKeysAreMaskedAtAnyDepthAndOthersKeepTheirValue(
            @ForAll long seed,
            @ForAll @IntRange(min = 1, max = 6) int maxDepth) throws OpenDataException {
        final JmxViewerProperties properties = new JmxViewerProperties();
        properties.setMaxDepth(maxDepth);
        final JmxValueConverter converter = new JmxValueConverter(properties, new SensitiveValueMasker(PATTERNS));

        // Root container is converted at depth 0, its entries at depth 1: at most maxDepth levels of containers.
        final Node root = container(new Random(seed), maxDepth, false);

        final JmxValueConverter.ConvertedValue result = converter.convert("attribute", root.input());

        assertThat(result.json()).isEqualTo(root.expected());
        assertThat(result.masked()).isEqualTo(root.hasMasked());
        assertThat(result.truncated()).isFalse();
    }

    private static Node container(Random random, int levelsLeft, boolean mustBeComposite) throws OpenDataException {
        final boolean composite = mustBeComposite || random.nextBoolean();
        final int size = 1 + random.nextInt(4);
        final Map<String, Object> input = new LinkedHashMap<>();
        final Map<String, Object> expected = new LinkedHashMap<>();
        final Map<String, OpenType<?>> types = new LinkedHashMap<>();
        boolean masked = false;
        for (int i = 0; i < size; i++) {
            final boolean sensitive = random.nextInt(3) == 0;
            final String key = sensitive ? sensitiveKey(random, i) : "safeKey" + i;
            final Node child = levelsLeft > 1 && random.nextInt(3) == 0
                    ? container(random, levelsLeft - 1, composite)
                    : leaf(random);
            input.put(key, child.input());
            types.put(key, child.type());
            if (sensitive) {
                expected.put(key, SensitiveValueMasker.MASK);
                masked = true;
            } else {
                expected.put(key, child.expected());
                masked = masked || child.hasMasked();
            }
        }
        if (!composite) {
            return new Node(input, SimpleType.STRING, expected, masked);
        }
        final String[] names = types.keySet().toArray(String[]::new);
        final OpenType<?>[] openTypes = types.values().toArray(OpenType<?>[]::new);
        final CompositeType type = new CompositeType("t", "t", names, names, openTypes);
        final CompositeData data = new CompositeDataSupport(type, input);
        return new Node(data, type, expected, masked);
    }

    private static Node leaf(Random random) {
        final Integer value = random.nextInt(1000);
        return new Node(value, SimpleType.INTEGER, value, false);
    }

    private static String sensitiveKey(Random random, int index) {
        final String pattern = PATTERNS.get(random.nextInt(PATTERNS.size()));
        final String cased = random.nextBoolean() ? pattern.toUpperCase(Locale.ROOT) : pattern;
        return "pre" + index + cased + "Suf";
    }
}
