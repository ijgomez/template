package org.myorganization.template.core.service.jmx;

import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.StringLength;
import org.myorganization.template.core.config.JmxViewerProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 5: Truncado de texto.
 *
 * <p><b>Validates: Requirements 5.4</b></p>
 */
class JmxValueConverterTextTruncationPropertyTest {

    @Property(tries = 100)
    void textIsCutToMinOfLengthAndLimit(
            @ForAll @StringLength(max = 300) String text,
            @ForAll @IntRange(min = 1, max = 300) int max) {
        final JmxViewerProperties properties = new JmxViewerProperties();
        properties.setMaxValueLength(max);
        final JmxValueConverter converter =
                new JmxValueConverter(properties, new SensitiveValueMasker(List.of("password")));

        final JmxValueConverter.ConvertedValue result = converter.convert("plainAttribute", text);

        assertThat(result.json()).isInstanceOf(String.class);
        final String converted = (String) result.json();
        assertThat(converted).hasSize(Math.min(text.length(), max));
        assertThat(text).startsWith(converted);
        assertThat(result.truncated()).isEqualTo(text.length() > max);
    }
}
