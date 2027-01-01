package org.myorganization.template.core.service.jmx;

import java.util.List;

import javax.management.MBeanServer;
import javax.management.ObjectName;

import org.mockito.Mockito;
import org.myorganization.template.core.config.JmxViewerProperties;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.exception.ValidationException;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Property 9: Un nombre inválido se rechaza con 400.
 *
 * <p><b>Validates: Requirements 4.7</b></p>
 */
class JmxViewerServiceInvalidNamePropertyTest {

    @Property(tries = 100)
    void invalidOrPatternNamesAreRejectedWithoutReadingTheServer(
            @ForAll("invalidNames") String name) {
        // given
        final MBeanServer server = mock(MBeanServer.class);
        final JmxViewerService service = new JmxViewerService(server,
                new JmxValueConverter(new JmxViewerProperties(), new SensitiveValueMasker(List.of("password"))),
                mock(AuditService.class));

        // when / then
        assertThatThrownBy(() -> service.getMBean(name, "tester"))
                .isInstanceOf(ValidationException.class);
        Mockito.verifyNoInteractions(server);
    }

    @Provide
    Arbitrary<String> invalidNames() {
        // Without ':' an ObjectName is malformed
        final Arbitrary<String> malformed = Arbitraries.strings()
                .alpha().numeric().withChars(' ', '=', ',', '"')
                .ofMinLength(1).ofMaxLength(30);
        // Wildcard patterns
        final Arbitrary<String> domain = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(10);
        final Arbitrary<String> key = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(8);
        final Arbitrary<String> patterns = Arbitraries.oneOf(
                domain.map(d -> d + ":*"),
                domain.map(d -> d + "*:*"),
                domain.map(d -> "?" + d + ":type=x,*"),
                key.map(k -> "d:" + k + "=*"),
                key.map(k -> "d:" + k + "=a?b"));
        // Has ':' but no valid key=value list
        final Arbitrary<String> badAfterColon = domain.map(d -> d + ":nokeyvalue");
        return Arbitraries.oneOf(malformed, patterns, badAfterColon)
                .filter(JmxViewerServiceInvalidNamePropertyTest::isInvalidOrPattern);
    }

    private static boolean isInvalidOrPattern(String candidate) {
        try {
            return new ObjectName(candidate).isPattern();
        } catch (Exception e) {
            return true;
        }
    }
}
