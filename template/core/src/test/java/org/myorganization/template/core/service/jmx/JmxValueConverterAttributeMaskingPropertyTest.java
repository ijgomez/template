package org.myorganization.template.core.service.jmx;

import java.util.List;
import java.util.Locale;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.StringLength;
import org.myorganization.template.core.config.JmxViewerProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 7: Enmascarado por nombre de atributo.
 *
 * <p><b>Validates: Requirements 6.1, 6.2</b></p>
 */
class JmxValueConverterAttributeMaskingPropertyTest {

    private static final List<String> PATTERNS = List.of("password", "secret", "token", "credential", "key");

    private final JmxValueConverter converter =
            new JmxValueConverter(new JmxViewerProperties(), new SensitiveValueMasker(PATTERNS));

    @Provide
    Arbitrary<String> sensitiveNames() {
        final Arbitrary<String> pattern = Arbitraries.of(PATTERNS).flatMap(p ->
                Arbitraries.integers().between(0, 1 << p.length()).map(mask -> {
                    final StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < p.length(); i++) {
                        final char c = p.charAt(i);
                        sb.append((mask >> i & 1) == 1 ? Character.toUpperCase(c) : c);
                    }
                    return sb.toString();
                }));
        final Arbitrary<String> affix = Arbitraries.strings().alpha().numeric().ofMaxLength(10);
        return pattern.flatMap(p -> affix.flatMap(pre -> affix.map(suf -> pre + p + suf)));
    }

    @Provide
    Arbitrary<String> plainNames() {
        return Arbitraries.strings().alpha().numeric().ofMinLength(1).ofMaxLength(20)
                .filter(n -> PATTERNS.stream().noneMatch(p -> n.toLowerCase(Locale.ROOT).contains(p)));
    }

    @Property(tries = 100)
    void sensitiveNamesAreMasked(
            @ForAll("sensitiveNames") String name,
            @ForAll @StringLength(max = 50) String value) {
        final JmxValueConverter.ConvertedValue result = converter.convert(name, value);

        assertThat(result.json()).isEqualTo(SensitiveValueMasker.MASK);
        assertThat(result.masked()).isTrue();
    }

    @Property(tries = 100)
    void nonSensitiveNamesAreNotMasked(
            @ForAll("plainNames") String name,
            @ForAll @StringLength(max = 50) String value) {
        final JmxValueConverter.ConvertedValue result = converter.convert(name, value);

        assertThat(result.masked()).isFalse();
        assertThat(result.json()).isEqualTo(value);
    }
}
