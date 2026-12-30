package org.myorganization.template.core.service.jmx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import javax.management.MBeanServer;
import javax.management.MBeanServerFactory;
import javax.management.ObjectName;

import org.myorganization.template.core.config.JmxViewerProperties;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.JmxDomainDTO;
import org.myorganization.template.domain.dto.JmxMBeanSummaryDTO;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 1: Dominios y MBeans ordenados y contados.
 *
 * <p><b>Validates: Requirements 3.1, 3.2, 3.3</b></p>
 */
class JmxViewerServiceDomainsPropertyTest {

    private static final String USER = "tester";

    public interface SampleMBean {
        int getValue();
    }

    public static class Sample implements SampleMBean {
        @Override
        public int getValue() {
            return 1;
        }
    }

    @Provide
    Arbitrary<Set<ObjectName>> objectNames() {
        Arbitrary<String> domain = Arbitraries.strings().withChars("abcdABCD01.").ofMinLength(1).ofMaxLength(4);
        Arbitrary<String> id = Arbitraries.strings().withChars("xyzXYZ01").ofMinLength(1).ofMaxLength(4);
        return domain.flatMap(d -> id.map(i -> Map.entry(d, i)))
                .list().ofMaxSize(25)
                .map(pairs -> {
                    Set<ObjectName> names = new TreeSet<>();
                    for (Map.Entry<String, String> p : pairs) {
                        try {
                            names.add(new ObjectName(p.getKey(), "name", p.getValue()));
                        } catch (Exception e) {
                            // generated value is not a valid ObjectName: skip it
                        }
                    }
                    return names;
                });
    }

    @Property(tries = 100)
    void domainsAndMBeansAreSortedAndCounted(@ForAll("objectNames") Set<ObjectName> names) throws Exception {
        // given
        MBeanServer server = MBeanServerFactory.newMBeanServer();
        {
            Set<ObjectName> all = new TreeSet<>(names);
            for (ObjectName name : names) {
                server.registerMBean(new Sample(), name);
            }
            all.add(new ObjectName("JMImplementation:type=MBeanServerDelegate"));
            Map<String, List<String>> expected = new TreeMap<>();
            for (ObjectName name : all) {
                expected.computeIfAbsent(name.getDomain(), k -> new java.util.ArrayList<>()).add(name.toString());
            }
            expected.values().forEach(list -> list.sort(Comparator.naturalOrder()));
            JmxViewerService service = new JmxViewerService(server,
                    new JmxValueConverter(new JmxViewerProperties(), new SensitiveValueMasker(List.of("password"))),
                    mock(AuditService.class));

            // when
            List<JmxDomainDTO> domains = service.listDomains(USER);

            // then
            assertThat(domains).extracting(JmxDomainDTO::name)
                    .containsExactlyElementsOf(expected.keySet());
            for (JmxDomainDTO dto : domains) {
                assertThat(dto.mbeanCount()).isEqualTo(expected.get(dto.name()).size());
                List<JmxMBeanSummaryDTO> mbeans = service.listMBeans(dto.name(), null, USER);
                assertThat(mbeans).extracting(JmxMBeanSummaryDTO::objectName)
                        .containsExactlyElementsOf(expected.get(dto.name()));
            }
        }
    }
}
