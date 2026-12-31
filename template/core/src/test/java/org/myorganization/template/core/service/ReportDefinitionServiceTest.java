package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.myorganization.template.core.audit.AuditDetailContext;
import org.myorganization.template.core.repository.ReportDefinitionRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.domain.dto.QueryDef;
import org.myorganization.template.domain.dto.ReportDefinitionDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.dto.ReportDefinitionSaveResult;
import org.myorganization.template.domain.dto.ReportDefinitionTestResult;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.ReportDefinition;
import org.myorganization.template.domain.enums.ReportQueryLanguage;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Pageable;

class ReportDefinitionServiceTest {

    private static final Long REPORT_ID = 10L;
    private static final String JSON = "{\"schemaVersion\":1}";

    private ReportRepository reportRepository;
    private ReportDefinitionRepository definitionRepository;
    private ReportDefinitionValidator validator;
    private ReportParameterConverter converter;
    private ReportQueryExecutor executor;
    private ReportDefinitionService service;
    private Report report;

    @BeforeEach
    void setUp() {
        reportRepository = mock(ReportRepository.class);
        definitionRepository = mock(ReportDefinitionRepository.class);
        validator = mock(ReportDefinitionValidator.class);
        converter = mock(ReportParameterConverter.class);
        executor = mock(ReportQueryExecutor.class);
        service = new ReportDefinitionService(reportRepository, definitionRepository, validator, converter, executor);
        report = new Report();
        report.setId(REPORT_ID);
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(report));
        when(definitionRepository.save(any(ReportDefinition.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        AuditDetailContext.clear();
    }

    private static ReportDefinitionDocument document() {
        return new ReportDefinitionDocument(1, List.of(),
                new QueryDef(ReportQueryLanguage.SQL, "default", "SELECT 1 AS a"), List.of());
    }

    private void givenValid() {
        when(validator.validate(JSON)).thenReturn(new ReportDefinitionValidation(List.of(), document()));
    }

    @Test
    void findByReportId_shouldReturnDefinition_whenExists() {
        // given
        ReportDefinition entity = new ReportDefinition();
        entity.setReport(report);
        entity.setSchemaVersion(1);
        entity.setDefinition(JSON);
        when(definitionRepository.findByReportId(REPORT_ID)).thenReturn(Optional.of(entity));

        // when
        Optional<ReportDefinitionDTO> result = service.findByReportId(REPORT_ID);

        // then
        assertThat(result).isPresent();
        assertThat(result.get().reportId()).isEqualTo(REPORT_ID);
        assertThat(result.get().definition()).isEqualTo(JSON);
    }

    @Test
    void findByReportId_shouldReturnEmpty_whenReportHasNoDefinition() {
        when(definitionRepository.findByReportId(REPORT_ID)).thenReturn(Optional.empty());

        assertThat(service.findByReportId(REPORT_ID)).isEmpty();
    }

    @Test
    void findByReportId_shouldThrow_whenReportDoesNotExist() {
        when(reportRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByReportId(99L)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void save_shouldCreateDefinition_whenValidAndNew() {
        // given
        givenValid();
        when(definitionRepository.findByReportId(REPORT_ID)).thenReturn(Optional.empty());

        // when
        ReportDefinitionSaveResult result = service.save(REPORT_ID, JSON);

        // then
        assertThat(result.errors()).isEmpty();
        assertThat(result.definition()).isNotNull();
        ArgumentCaptor<ReportDefinition> saved = ArgumentCaptor.forClass(ReportDefinition.class);
        verify(definitionRepository).save(saved.capture());
        assertThat(saved.getValue().getReport()).isSameAs(report);
        assertThat(saved.getValue().getSchemaVersion()).isEqualTo(1);
        assertThat(saved.getValue().getDefinition()).isEqualTo(JSON);
        AuditDetailContext.Message message = AuditDetailContext.consumeMessage();
        assertThat(message.key()).isEqualTo("audit.report.definition.created");
        assertThat(message.args()).hasSize(2).doesNotContain(JSON);
    }

    @Test
    void save_shouldReplaceExistingDefinition_whenValid() {
        // given
        givenValid();
        ReportDefinition existing = new ReportDefinition();
        existing.setDefinition("{}");
        when(definitionRepository.findByReportId(REPORT_ID)).thenReturn(Optional.of(existing));

        // when
        service.save(REPORT_ID, JSON);

        // then
        verify(definitionRepository).save(existing);
        assertThat(existing.getDefinition()).isEqualTo(JSON);
        assertThat(AuditDetailContext.consumeMessage().key()).isEqualTo("audit.report.definition.updated");
    }

    @Test
    void save_shouldReturnErrorsWithoutSaving_whenInvalid() {
        // given
        when(validator.validate(JSON)).thenReturn(new ReportDefinitionValidation(List.of("bad", "worse"), null));

        // when
        ReportDefinitionSaveResult result = service.save(REPORT_ID, JSON);

        // then
        assertThat(result.errors()).containsExactly("bad", "worse");
        assertThat(result.definition()).isNull();
        verify(definitionRepository, never()).save(any());
        AuditDetailContext.Message message = AuditDetailContext.consumeMessage();
        assertThat(message.key()).isEqualTo("audit.report.definition.rejected");
        assertThat(message.args()).endsWith("2").doesNotContain(JSON);
    }

    @Test
    void save_shouldThrow_whenReportDoesNotExist() {
        when(reportRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.save(99L, JSON)).isInstanceOf(EntityNotFoundException.class);
        verifyNoInteractions(validator);
    }

    @Test
    void test_shouldRunWithTenRowLimit_withoutSaving() {
        // given
        givenValid();
        Map<String, Object> converted = Map.of("a", "1");
        when(converter.convert(any(), any())).thenReturn(converted);
        ReportResultDTO executed = new ReportResultDTO(List.of(), List.of(Map.of("a", 1)), 1, 1, 10, 0);
        when(executor.execute(any(), any(), any(Pageable.class))).thenReturn(executed);

        // when
        ReportDefinitionTestResult result = service.test(REPORT_ID, JSON, Map.of("a", "1"));

        // then
        assertThat(result.errors()).isEmpty();
        assertThat(result.result()).isSameAs(executed);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(executor).execute(any(), any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(ReportDefinitionService.TEST_MAX_ROWS);
        assertThat(pageable.getValue().getPageNumber()).isZero();
        verify(definitionRepository, never()).save(any());
    }

    @Test
    void test_shouldReturnErrorsWithoutExecuting_whenDefinitionIsInvalid() {
        when(validator.validate(JSON)).thenReturn(new ReportDefinitionValidation(List.of("bad"), null));

        ReportDefinitionTestResult result = service.test(REPORT_ID, JSON, Map.of());

        assertThat(result.errors()).containsExactly("bad");
        assertThat(result.result()).isNull();
        verifyNoInteractions(executor);
    }

    @Test
    void test_shouldReturnValidationMessage_whenFilterValuesAreInvalid() {
        // given
        givenValid();
        when(converter.convert(any(), any())).thenThrow(new ValidationException("Missing mandatory filters: from"));

        // when
        ReportDefinitionTestResult result = service.test(REPORT_ID, JSON, null);

        // then
        assertThat(result.errors()).containsExactly("Missing mandatory filters: from");
        verifyNoInteractions(executor);
    }

    @Test
    void test_shouldHideDriverMessage_whenExecutionFails() {
        // given (Property 7)
        givenValid();
        when(converter.convert(any(), any())).thenReturn(Map.of());
        when(executor.execute(any(), any(), any(Pageable.class)))
                .thenThrow(new DataAccessResourceFailureException("ERROR: relation \"secret_table\" does not exist"));

        // when
        ReportDefinitionTestResult result = service.test(REPORT_ID, JSON, Map.of());

        // then
        assertThat(result.errors()).containsExactly("The query could not be executed");
        assertThat(String.join("", result.errors())).doesNotContain("secret_table");
    }

    @Test
    void test_shouldThrow_whenReportDoesNotExist() {
        when(reportRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.test(99L, JSON, Map.of())).isInstanceOf(EntityNotFoundException.class);
    }
}
