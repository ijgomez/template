package org.myorganization.template.core.service.jmx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.lang.management.ManagementFactory;
import java.util.List;

import javax.management.MBeanServer;
import javax.management.ObjectName;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.config.JmxViewerProperties;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.JmxAttributeDTO;
import org.myorganization.template.domain.dto.JmxMBeanDetailDTO;

/**
 * Integration tests of {@link JmxViewerService} against the real platform {@link MBeanServer}.
 *
 * <p><b>Validates: Requirements 4.2, 4.3, 6.1</b>
 */
class JmxViewerServiceIT {

    private static final String SECRET_VALUE = "s3cr3t-value-must-not-leak";
    private static final String TEST_MBEAN = "test.jmx.it:type=Credentials";

    private final MBeanServer server = ManagementFactory.getPlatformMBeanServer();
    private final ObjectName testName = name(TEST_MBEAN);
    private JmxViewerService service;

    /** Standard MBean interface with a sensitive attribute. */
    public interface CredentialsMBean {
        String getPassword();

        String getUser();
    }

    /** Test MBean exposing a sensitive and a regular attribute. */
    public static class Credentials implements CredentialsMBean {
        @Override
        public String getPassword() {
            return SECRET_VALUE;
        }

        @Override
        public String getUser() {
            return "admin";
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        final JmxViewerProperties properties = new JmxViewerProperties();
        final JmxValueConverter converter = new JmxValueConverter(properties,
                new SensitiveValueMasker(properties.getSensitivePatterns()));
        service = new JmxViewerService(server, converter, mock(AuditService.class));
        if (!server.isRegistered(testName)) {
            server.registerMBean(new Credentials(), testName);
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server.isRegistered(testName)) {
            server.unregisterMBean(testName);
        }
    }

    @Test
    void memoryMBeanReturnsAttributesAndOperations() {
        final JmxMBeanDetailDTO detail = service.getMBean("java.lang:type=Memory", "tester");

        assertThat(detail.objectName()).isEqualTo("java.lang:type=Memory");
        assertThat(detail.attributes()).extracting(JmxAttributeDTO::name)
                .contains("HeapMemoryUsage", "NonHeapMemoryUsage", "Verbose");
        assertThat(detail.attributes()).filteredOn(a -> "HeapMemoryUsage".equals(a.name()))
                .singleElement().satisfies(a -> {
                    assertThat(a.error()).isNull();
                    assertThat(a.value()).isNotNull();
                });
        assertThat(detail.operations()).extracting(o -> o.name()).contains("gc");
    }

    @Test
    void runtimeMBeanReturnsAttributesAndOperations() {
        final JmxMBeanDetailDTO detail = service.getMBean("java.lang:type=Runtime", "tester");

        assertThat(detail.attributes()).extracting(JmxAttributeDTO::name)
                .contains("VmName", "Uptime", "StartTime");
        assertThat(detail.attributes()).filteredOn(a -> "Uptime".equals(a.name()))
                .singleElement().satisfies(a -> assertThat(a.value()).isNotNull());
        assertThat(detail.operations()).isNotNull();
    }

    @Test
    void sensitiveAttributeIsMaskedAndSecretNeverReturned() {
        final JmxMBeanDetailDTO detail = service.getMBean(TEST_MBEAN, "tester");

        final JmxAttributeDTO password = detail.attributes().stream()
                .filter(a -> "Password".equals(a.name())).findFirst().orElseThrow();
        assertThat(password.masked()).isTrue();
        assertThat(password.value()).isEqualTo(SensitiveValueMasker.MASK);
        final JmxAttributeDTO user = detail.attributes().stream()
                .filter(a -> "User".equals(a.name())).findFirst().orElseThrow();
        assertThat(user.masked()).isFalse();
        assertThat(user.value()).isEqualTo("admin");
        assertThat(List.of(detail.toString())).noneMatch(s -> s.contains(SECRET_VALUE));
    }

    private static ObjectName name(String value) {
        try {
            return new ObjectName(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
