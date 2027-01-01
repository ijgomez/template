package org.myorganization.template.core.service.jmx;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.management.MBeanServer;
import javax.management.MBeanServerFactory;
import javax.management.ObjectName;
import javax.management.StandardMBean;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.CharRange;
import net.jqwik.api.constraints.NumericChars;
import net.jqwik.api.constraints.Size;
import net.jqwik.api.constraints.StringLength;
import org.myorganization.template.core.config.JmxViewerProperties;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.JmxMBeanSummaryDTO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Property 2: La búsqueda filtra por subcadena sin distinguir mayúsculas.
 *
 * <p><b>Validates: Requirements 3.4</b></p>
 */
class JmxViewerServiceSearchPropertyTest {

    /** Marker MBean interface used to register real MBeans in an isolated server. */
    public interface DummyMBean {
        int getValue();
    }

    /** Trivial implementation of {@link DummyMBean}. */
    public static class Dummy implements DummyMBean {
        @Override
        public int getValue() {
            return 1;
        }
    }

    @Property(tries = 100)
    void searchReturnsExactlyMBeansContainingTextIgnoringCase(
            @ForAll @Size(max = 12) List<@StringLength(min = 1, max = 5) @CharRange(from = 'a', to = 'c')
                    @CharRange(from = 'A', to = 'C') @NumericChars String> domains,
            @ForAll @Size(max = 12) List<@StringLength(min = 1, max = 5) @CharRange(from = 'a', to = 'c')
                    @CharRange(from = 'A', to = 'C') @NumericChars String> values,
            @ForAll @StringLength(min = 1, max = 3) @CharRange(from = 'a', to = 'c')
                    @CharRange(from = 'A', to = 'C') String search) throws Exception {
        // given
        final MBeanServer server = MBeanServerFactory.newMBeanServer();
        {
            final Set<ObjectName> registered = new LinkedHashSet<>();
            for (int i = 0; i < Math.min(domains.size(), values.size()); i++) {
                final ObjectName name = new ObjectName(domains.get(i) + ":name=" + values.get(i));
                if (registered.add(name)) {
                    server.registerMBean(new StandardMBean(new Dummy(), DummyMBean.class), name);
                }
            }
            final JmxViewerService service = new JmxViewerService(server,
                    new JmxValueConverter(new JmxViewerProperties(), new SensitiveValueMasker(List.of("password"))),
                    mock(AuditService.class));
            final String needle = search.toLowerCase(Locale.ROOT);
            // the server also holds the JMImplementation delegate, so the universe is what it reports
            final List<String> expected = server.queryNames(null, null).stream()
                    .map(ObjectName::toString)
                    .filter(text -> text.toLowerCase(Locale.ROOT).contains(needle))
                    .sorted()
                    .toList();

            // when
            final List<String> lower = names(service.listMBeans(null, search.toLowerCase(Locale.ROOT), "user"));
            final List<String> upper = names(service.listMBeans(null, search.toUpperCase(Locale.ROOT), "user"));
            final List<String> asGiven = names(service.listMBeans(null, search, "user"));

            // then
            assertThat(asGiven).containsExactlyElementsOf(expected);
            assertThat(lower).containsExactlyElementsOf(expected);
            assertThat(upper).containsExactlyElementsOf(expected);
        }
    }

    private static List<String> names(List<JmxMBeanSummaryDTO> summaries) {
        return summaries.stream().map(JmxMBeanSummaryDTO::objectName).toList();
    }
}
