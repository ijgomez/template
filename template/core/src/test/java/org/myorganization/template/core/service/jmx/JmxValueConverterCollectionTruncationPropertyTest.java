package org.myorganization.template.core.service.jmx;

import java.util.ArrayList;
import java.util.List;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.myorganization.template.core.config.JmxViewerProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 4: Truncado de colecciones.
 *
 * <p><b>Validates: Requirements 5.3</b></p>
 */
class JmxValueConverterCollectionTruncationPropertyTest {

    @Property(tries = 100)
    void collectionIsTruncatedToLimitKeepingOrder(
            @ForAll @Size(max = 60) List<@IntRange(min = -1000, max = 1000) Integer> items,
            @ForAll @IntRange(min = 1, max = 80) int limit) {
        final JmxViewerProperties properties = new JmxViewerProperties();
        properties.setMaxCollectionItems(limit);
        final JmxValueConverter converter = new JmxValueConverter(properties,
                new SensitiveValueMasker(List.of("password")));

        final JmxValueConverter.ConvertedValue result = converter.convert("items", new ArrayList<>(items));

        final int expected = Math.min(items.size(), limit);
        assertThat(result.json()).isInstanceOf(List.class);
        final List<Object> converted = new ArrayList<>((List<?>) result.json());
        assertThat(converted).hasSize(expected);
        assertThat(converted).containsExactlyElementsOf(new ArrayList<Object>(items.subList(0, expected)));
        assertThat(result.truncated()).isEqualTo(items.size() > limit);
    }
}
