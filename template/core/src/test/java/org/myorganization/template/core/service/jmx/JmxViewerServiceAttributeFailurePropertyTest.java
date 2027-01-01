package org.myorganization.template.core.service.jmx;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.management.Attribute;
import javax.management.AttributeList;
import javax.management.AttributeNotFoundException;
import javax.management.DynamicMBean;
import javax.management.MBeanAttributeInfo;
import javax.management.MBeanException;
import javax.management.MBeanInfo;
import javax.management.MBeanServer;
import javax.management.MBeanServerFactory;
import javax.management.ObjectName;
import javax.management.ReflectionException;

import org.myorganization.template.core.config.JmxViewerProperties;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.JmxAttributeDTO;
import org.myorganization.template.domain.dto.JmxMBeanDetailDTO;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Property 6: Un atributo que falla no afecta a los demás.
 *
 * <p><b>Validates: Requirements 5.5</b></p>
 */
class JmxViewerServiceAttributeFailurePropertyTest {

    private static final String OBJECT_NAME = "test.jmx:type=Failing";

    @Property(tries = 100)
    void failingAttributesDoNotAffectTheOthers(
            @ForAll @Size(min = 1, max = 15) List<Boolean> failing) throws Exception {
        // given
        final MBeanServer server = MBeanServerFactory.newMBeanServer();
        {
            server.registerMBean(new FailingMBean(failing), new ObjectName(OBJECT_NAME));
            final JmxViewerProperties properties = new JmxViewerProperties();
            final JmxValueConverter converter =
                    new JmxValueConverter(properties, new SensitiveValueMasker(List.of("password")));
            final JmxViewerService service =
                    new JmxViewerService(server, converter, mock(AuditService.class));

            // when
            final JmxMBeanDetailDTO detail = service.getMBean(OBJECT_NAME, "tester");

            // then
            assertThat(detail.attributes()).hasSize(failing.size());
            final Map<String, JmxAttributeDTO> byName = detail.attributes().stream()
                    .collect(Collectors.toMap(JmxAttributeDTO::name, a -> a));
            for (int i = 0; i < failing.size(); i++) {
                final JmxAttributeDTO attribute = byName.get(attributeName(i));
                assertThat(attribute).isNotNull();
                if (failing.get(i)) {
                    assertThat(attribute.error()).isNotBlank();
                    assertThat(attribute.value()).isNull();
                } else {
                    assertThat(attribute.error()).isNull();
                    assertThat(attribute.value()).isEqualTo(attributeValue(i));
                }
            }
        }
    }

    private static String attributeName(int index) {
        return "attr" + index;
    }

    private static String attributeValue(int index) {
        return "value-" + index;
    }

    /** Read-only dynamic MBean whose attributes throw on read when flagged as failing. */
    private static final class FailingMBean implements DynamicMBean {

        private final List<Boolean> failing;

        FailingMBean(List<Boolean> failing) {
            this.failing = failing;
        }

        @Override
        public Object getAttribute(String attribute) throws AttributeNotFoundException, MBeanException,
                ReflectionException {
            for (int i = 0; i < failing.size(); i++) {
                if (attributeName(i).equals(attribute)) {
                    if (failing.get(i)) {
                        switch (i % 3) {
                            case 0 -> throw new IllegalStateException("boom");
                            case 1 -> throw new UnsupportedOperationException("nope");
                            default -> throw new MBeanException(new Exception("checked"));
                        }
                    }
                    return attributeValue(i);
                }
            }
            throw new AttributeNotFoundException(attribute);
        }

        @Override
        public void setAttribute(Attribute attribute) {
            throw new UnsupportedOperationException();
        }

        @Override
        public AttributeList getAttributes(String[] attributes) {
            throw new UnsupportedOperationException();
        }

        @Override
        public AttributeList setAttributes(AttributeList attributes) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Object invoke(String actionName, Object[] params, String[] signature) {
            throw new UnsupportedOperationException();
        }

        @Override
        public MBeanInfo getMBeanInfo() {
            final List<MBeanAttributeInfo> infos = new ArrayList<>();
            for (int i = 0; i < failing.size(); i++) {
                infos.add(new MBeanAttributeInfo(attributeName(i), String.class.getName(), "attribute", true,
                        false, false));
            }
            return new MBeanInfo(FailingMBean.class.getName(), "Failing MBean",
                    infos.toArray(new MBeanAttributeInfo[0]), null, null, null);
        }
    }
}
