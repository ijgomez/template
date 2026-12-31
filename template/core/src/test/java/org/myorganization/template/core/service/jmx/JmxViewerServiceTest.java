package org.myorganization.template.core.service.jmx;

import java.util.Locale;
import org.myorganization.template.core.audit.AuditMessages;
import java.util.List;
import java.util.Set;

import javax.management.InstanceNotFoundException;
import javax.management.IntrospectionException;
import javax.management.MBeanAttributeInfo;
import javax.management.MBeanInfo;
import javax.management.MBeanOperationInfo;
import javax.management.MBeanParameterInfo;
import javax.management.MBeanServer;
import javax.management.ObjectName;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.config.JmxViewerProperties;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.dto.JmxMBeanDetailDTO;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests of {@link JmxViewerService}.
 *
 * <p><b>Validates: Requirements 4.1, 4.6, 4.7, 7.1, 7.2, 7.3, 7.4</b></p>
 */
@ExtendWith(MockitoExtension.class)
class JmxViewerServiceTest {

    private static final String NAME = "test.jmx:type=Sample";
    private static final String SENTINEL = "SENTINEL-VALUE-9f3a";
    private static final String USER = "auditor";

    @Mock
    private MBeanServer mBeanServer;

    @Mock
    private AuditService auditService;

    private JmxViewerService service;

    @BeforeEach
    void setUp() {
        final JmxValueConverter converter =
                new JmxValueConverter(new JmxViewerProperties(), new SensitiveValueMasker(List.of("password")));
        service = new JmxViewerService(mBeanServer, converter, auditService);
    }

    @Test
    void should_throwNotFound_when_mbeanIsNotRegistered() throws Exception {
        // given
        when(mBeanServer.isRegistered(new ObjectName(NAME))).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> service.getMBean(NAME, USER)).isInstanceOf(EntityNotFoundException.class);
        assertThat(text(lastAudit())).isEqualTo("[GET_MBEAN][NOT_FOUND] " + NAME);
    }

    @Test
    void should_throwNotFound_when_mbeanDisappearsWhileReading() throws Exception {
        // given
        final ObjectName objectName = new ObjectName(NAME);
        when(mBeanServer.isRegistered(objectName)).thenReturn(true);
        when(mBeanServer.getMBeanInfo(objectName)).thenThrow(new InstanceNotFoundException());

        // when / then
        assertThatThrownBy(() -> service.getMBean(NAME, USER)).isInstanceOf(EntityNotFoundException.class);
        assertThat(text(lastAudit())).contains("NOT_FOUND").contains(NAME);
    }

    @Test
    void should_throwValidation_when_nameIsMalformed() {
        // when / then
        assertThatThrownBy(() -> service.getMBean("not a valid name", USER))
                .isInstanceOf(ValidationException.class);
        assertThat(text(lastAudit())).contains("INVALID").contains("not a valid name");
    }

    @Test
    void should_throwValidation_when_nameIsAPattern() {
        // when / then
        assertThatThrownBy(() -> service.getMBean("test.jmx:*", USER)).isInstanceOf(ValidationException.class);
        assertThat(text(lastAudit())).contains("INVALID");
    }

    @Test
    void should_throwValidation_when_nameIsNull() {
        // when / then
        assertThatThrownBy(() -> service.getMBean(null, USER)).isInstanceOf(ValidationException.class);
    }

    @Test
    void should_returnMetadata_when_mbeanExists() throws Exception {
        // given
        stubSample();

        // when
        final JmxMBeanDetailDTO detail = service.getMBean(NAME, USER);

        // then
        assertThat(detail.objectName()).isEqualTo(NAME);
        assertThat(detail.className()).isEqualTo("com.example.Sample");
        assertThat(detail.description()).isEqualTo("Sample description");
        assertThat(detail.operations()).hasSize(1);
        assertThat(detail.operations().get(0).name()).isEqualTo("reset");
        assertThat(detail.operations().get(0).returnType()).isEqualTo("void");
        assertThat(detail.operations().get(0).parameters()).hasSize(1);
        assertThat(detail.attributes()).hasSize(1);
        assertThat(detail.attributes().get(0).name()).isEqualTo("Label");
    }

    @Test
    void should_auditUserAndObjectName_when_detailIsRead() throws Exception {
        // given
        stubSample();

        // when
        service.getMBean(NAME, USER);

        // then
        final AuditLogEntry entry = lastAudit();
        assertThat(entry.username()).isEqualTo(USER);
        assertThat(entry.operationType()).isEqualTo(OperationType.EXECUTE);
        assertThat(entry.section()).isEqualTo(AuditSection.SYSTEM);
        assertThat(entry.entityName()).isEqualTo(JmxViewerService.ENTITY_NAME);
        assertThat(text(entry)).isEqualTo("[GET_MBEAN][SUCCESS] " + NAME);
    }

    @Test
    void should_notAuditAttributeValues_when_detailIsRead() throws Exception {
        // given
        stubSample();

        // when
        final JmxMBeanDetailDTO detail = service.getMBean(NAME, USER);

        // then
        assertThat(detail.attributes().get(0).value()).isNotNull();
        final ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditService, org.mockito.Mockito.atLeastOnce()).log(captor.capture());
        assertThat(captor.getAllValues()).noneMatch(e -> e.toString().contains(SENTINEL));
    }

    @Test
    void should_auditFailure_when_metadataCannotBeRead() throws Exception {
        // given
        final ObjectName objectName = new ObjectName(NAME);
        when(mBeanServer.isRegistered(objectName)).thenReturn(true);
        when(mBeanServer.getMBeanInfo(objectName)).thenThrow(new IntrospectionException("broken"));

        // when / then
        assertThatThrownBy(() -> service.getMBean(NAME, USER)).isInstanceOf(IllegalStateException.class);
        assertThat(text(lastAudit())).isEqualTo("[GET_MBEAN][FAILED] " + NAME);
    }

    @Test
    void should_stillReturnDetail_when_auditFails() throws Exception {
        // given
        stubSample();
        doThrow(new IllegalStateException("audit down")).when(auditService).log(any());

        // when
        final JmxMBeanDetailDTO detail = service.getMBean(NAME, USER);

        // then
        assertThat(detail.objectName()).isEqualTo(NAME);
    }

    @Test
    void should_auditUserOnly_when_domainTreeIsListed() throws Exception {
        // given
        when(mBeanServer.getDomains()).thenReturn(new String[] {"test.jmx"});
        when(mBeanServer.queryNames(null, null)).thenReturn(Set.of(new ObjectName(NAME)));

        // when
        final var domains = service.listDomains(USER);

        // then
        assertThat(domains).hasSize(1);
        assertThat(domains.get(0).mbeanCount()).isEqualTo(1);
        final AuditLogEntry entry = lastAudit();
        assertThat(entry.username()).isEqualTo(USER);
        assertThat(entry.entityName()).isEqualTo(JmxViewerService.ENTITY_NAME);
        assertThat(text(entry)).isEqualTo("[LIST_DOMAINS]");
    }

    @Test
    void should_auditUser_when_mbeansAreListed() throws Exception {
        // given
        when(mBeanServer.queryNames(null, null)).thenReturn(Set.of(new ObjectName(NAME)));

        // when
        final var result = service.listMBeans("test.jmx", "sample", USER);

        // then
        assertThat(result).hasSize(1);
        final AuditLogEntry entry = lastAudit();
        assertThat(entry.username()).isEqualTo(USER);
        assertThat(text(entry)).startsWith("[LIST_MBEANS]");
    }

    private void stubSample() throws Exception {
        final ObjectName objectName = new ObjectName(NAME);
        final MBeanInfo info = new MBeanInfo("com.example.Sample", "Sample description",
                new MBeanAttributeInfo[] {
                    new MBeanAttributeInfo("Label", String.class.getName(), "label", true, false, false)},
                null,
                new MBeanOperationInfo[] {
                    new MBeanOperationInfo("reset", "resets", new MBeanParameterInfo[] {
                        new MBeanParameterInfo("mode", String.class.getName(), "mode")},
                            "void", MBeanOperationInfo.ACTION)},
                null);
        when(mBeanServer.isRegistered(objectName)).thenReturn(true);
        when(mBeanServer.getMBeanInfo(objectName)).thenReturn(info);
        when(mBeanServer.getAttribute(objectName, "Label")).thenReturn(SENTINEL);
    }

    private AuditLogEntry lastAudit() {
        final ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditService, org.mockito.Mockito.atLeastOnce()).log(captor.capture());
        return captor.getValue();
    }

    /** English text of the detail message of an audit entry. */
    private static String text(AuditLogEntry entry) {
        return AuditMessages.resolve(entry.detailKey(), entry.detailArgs(), Locale.ENGLISH);
    }
}
