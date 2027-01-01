package org.myorganization.template.core.service.jmx;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.management.Attribute;
import javax.management.AttributeList;
import javax.management.DynamicMBean;
import javax.management.MBeanAttributeInfo;
import javax.management.MBeanInfo;
import javax.management.MBeanOperationInfo;
import javax.management.MBeanServer;
import javax.management.MBeanServerFactory;
import javax.management.ObjectName;

import org.myorganization.template.core.config.JmxViewerProperties;
import org.myorganization.template.core.service.AuditService;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.From;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Property 10: El servicio nunca modifica ni invoca.
 *
 * <p><b>Validates: Requirements 2.5</b></p>
 */
class JmxViewerServiceReadOnlyPropertyTest {

    private static final String OBJECT_NAME = "test.jmx:type=ReadOnly";
    private static final Set<String> FORBIDDEN = Set.of("setAttribute", "setAttributes", "invoke");

    @Property(tries = 100)
    void serviceNeverModifiesNorInvokes(@ForAll @Size(min = 1, max = 20) List<@From("calls") Call> calls)
            throws Exception {
        // given
        final MBeanServer real = MBeanServerFactory.newMBeanServer();
        final List<String> recorded = new ArrayList<>();
        final MBeanServer spy = (MBeanServer) Proxy.newProxyInstance(
                MBeanServer.class.getClassLoader(), new Class<?>[] {MBeanServer.class}, (proxy, method, args) -> {
                    recorded.add(method.getName());
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        real.registerMBean(new WritableMBean(), new ObjectName(OBJECT_NAME));
        final JmxValueConverter converter = new JmxValueConverter(new JmxViewerProperties(),
                new SensitiveValueMasker(List.of("password")));
        final JmxViewerService service = new JmxViewerService(spy, converter, mock(AuditService.class));

        // when
        for (Call call : calls) {
            try {
                switch (call.kind()) {
                    case 0 -> service.listDomains("tester");
                    case 1 -> service.listMBeans(call.name(), call.name(), "tester");
                    default -> service.getMBean(call.name(), "tester");
                }
            } catch (RuntimeException expected) {
                // invalid, pattern or unknown names are rejected by the service
            }
        }

        // then
        assertThat(recorded).doesNotContainAnyElementsOf(FORBIDDEN);
    }

    @Provide
    Arbitrary<Call> calls() {
        final Arbitrary<String> names = Arbitraries.oneOf(
                Arbitraries.of(OBJECT_NAME, "test.jmx:type=Missing", "test.jmx:*", "java.lang:type=Runtime",
                        "not a name", "", "test.jmx"),
                Arbitraries.strings().ofMaxLength(20));
        return Arbitraries.integers().between(0, 2).flatMap(k -> names.map(n -> new Call(k, n)));
    }

    record Call(int kind, String name) {
    }

    /** Dynamic MBean with a writable attribute and an operation, so that writes could happen. */
    private static final class WritableMBean implements DynamicMBean {

        @Override
        public Object getAttribute(String attribute) {
            return "value";
        }

        @Override
        public void setAttribute(Attribute attribute) {
            throw new IllegalStateException("must not be written");
        }

        @Override
        public AttributeList getAttributes(String[] attributes) {
            return new AttributeList();
        }

        @Override
        public AttributeList setAttributes(AttributeList attributes) {
            throw new IllegalStateException("must not be written");
        }

        @Override
        public Object invoke(String actionName, Object[] params, String[] signature) {
            throw new IllegalStateException("must not be invoked");
        }

        @Override
        public MBeanInfo getMBeanInfo() {
            return new MBeanInfo(WritableMBean.class.getName(), "Writable MBean",
                    new MBeanAttributeInfo[] {
                        new MBeanAttributeInfo("attr", String.class.getName(), "attribute", true, true, false)},
                    null,
                    new MBeanOperationInfo[] {
                        new MBeanOperationInfo("op", "operation", null, "void", MBeanOperationInfo.ACTION)},
                    null);
        }
    }
}
