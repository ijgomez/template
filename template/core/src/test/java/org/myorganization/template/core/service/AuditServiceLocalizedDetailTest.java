package org.myorganization.template.core.service;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.repository.AuditLogRepository;
import org.myorganization.template.domain.criteria.AuditCriteria;
import org.myorganization.template.domain.dto.AuditLogDTO;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.entity.AuditLog;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests the storage of localized audit details (message key + arguments) and their
 * resolution in the language of the reader.
 */
@ExtendWith(MockitoExtension.class)
class AuditServiceLocalizedDetailTest {

    private static final String KEY = "audit.cluster.node.registered";

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private ParameterService parameterService;

    private AuditService auditService;

    @BeforeEach
    void setUp() {
        auditService = new AuditService(auditLogRepository, parameterService);
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("log: stores the key and the arguments as a JSON array, without text")
    void log_messageEntry_storesKeyAndArgs() {
        // given
        AuditLogEntry entry = AuditLogEntry.ofMessage("SYSTEM", OperationType.CREATE, AuditSection.CLUSTER,
                "1", "ClusterNode", KEY, "host-1", "10.0.0.1");
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        auditService.log(entry);

        // then
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();
        assertThat(saved.getDetailKey()).isEqualTo(KEY);
        assertThat(saved.getDetailArgs()).isEqualTo("[\"host-1\",\"10.0.0.1\"]");
        assertThat(saved.getDetail()).isNull();
    }

    @Test
    @DisplayName("findByCriteria: resolves the detail in English")
    void findByCriteria_englishReader_resolvesEnglishText() {
        // given
        LocaleContextHolder.setLocale(Locale.ENGLISH);

        // when
        AuditLogDTO dto = readSingle(localizedRow());

        // then
        assertThat(dto.detail()).isEqualTo("Node registered: hostname=host-1, ip=10.0.0.1");
    }

    @Test
    @DisplayName("findByCriteria: resolves the detail in Spanish")
    void findByCriteria_spanishReader_resolvesSpanishText() {
        // given
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));

        // when
        AuditLogDTO dto = readSingle(localizedRow());

        // then
        assertThat(dto.detail()).isEqualTo("Nodo registrado: hostname=host-1, ip=10.0.0.1");
    }

    @Test
    @DisplayName("findByCriteria: a language without bundle falls back to English")
    void findByCriteria_unsupportedLanguage_fallsBackToEnglish() {
        // given
        LocaleContextHolder.setLocale(Locale.forLanguageTag("fr"));

        // when
        AuditLogDTO dto = readSingle(localizedRow());

        // then
        assertThat(dto.detail()).isEqualTo("Node registered: hostname=host-1, ip=10.0.0.1");
    }

    @Test
    @DisplayName("findByCriteria: rows written before localization keep their free text")
    void findByCriteria_legacyRow_returnsStoredText() {
        // given
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));
        AuditLog row = baseRow();
        row.setDetail("Created user admin2");

        // when
        AuditLogDTO dto = readSingle(row);

        // then
        assertThat(dto.detail()).isEqualTo("Created user admin2");
    }

    @Test
    @DisplayName("findByCriteria: an unknown key is shown as the key followed by its arguments")
    void findByCriteria_unknownKey_returnsKeyAndArgs() {
        // given
        AuditLog row = baseRow();
        row.setDetailKey("audit.removed.key");
        row.setDetailArgs("[\"a\"]");

        // when
        AuditLogDTO dto = readSingle(row);

        // then
        assertThat(dto.detail()).isEqualTo("audit.removed.key [a]");
    }

    @Test
    @DisplayName("exportCsv: writes the detail in the export language and restores the request language")
    void exportCsv_usesExportLanguage_andRestoresRequestLocale() {
        // given
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        when(auditLogRepository.count(ArgumentMatchers.<Specification<AuditLog>>any())).thenReturn(1L);
        when(auditLogRepository.findAll(ArgumentMatchers.<Specification<AuditLog>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(localizedRow())));
        CsvContext ctx = new CsvContext(Locale.forLanguageTag("es"), ZoneId.of("UTC"), ",", 1000);

        // when
        String csv = new String(auditService.exportCsv(new AuditCriteria(null, null, null, null, null), ctx),
                StandardCharsets.UTF_8);

        // then
        assertThat(csv).contains("Nodo registrado: hostname=host-1");
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.ENGLISH);
    }

    private AuditLog localizedRow() {
        AuditLog row = baseRow();
        row.setDetailKey(KEY);
        row.setDetailArgs("[\"host-1\",\"10.0.0.1\"]");
        return row;
    }

    private static AuditLog baseRow() {
        AuditLog row = new AuditLog();
        row.setId(1L);
        row.setUsername("SYSTEM");
        row.setOperationType(OperationType.CREATE);
        row.setSection(AuditSection.CLUSTER);
        row.setEntityName("ClusterNode");
        return row;
    }

    private AuditLogDTO readSingle(AuditLog row) {
        Pageable pageable = PageRequest.of(0, 10);
        when(auditLogRepository.findAll(ArgumentMatchers.<Specification<AuditLog>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(row), pageable, 1));
        AuditCriteria criteria = new AuditCriteria(null, null, null, null, null);
        criteria.setPageable(pageable);
        return auditService.findByCriteria(criteria).getContent().get(0);
    }
}
