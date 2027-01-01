package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.myorganization.template.core.config.ReportProperties;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ReportDefinitionRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.repository.UserRepository;
import org.myorganization.template.domain.dto.ReportColumnDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.dto.ReportFilterDTO;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.entity.Profile;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.ReportDefinition;
import org.myorganization.template.domain.entity.User;
import org.myorganization.template.domain.enums.ExportFormat;
import org.myorganization.template.domain.enums.ReportColumnType;
import org.myorganization.template.domain.exception.AccessDeniedException;
import org.myorganization.template.domain.exception.ReportExportException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * {@link ReportService} with report definitions: Property 6 (access and mandatory filters are
 * checked before any SQL runs), placeholder without definition and real CSV export.
 */
class ReportServiceDefinitionTest {

    private static final Long REPORT_ID = 10L;
    private static final Long USER_ID = 1L;
    private static final Long PROFILE_ID = 5L;

    private ReportRepository reportRepository;
    private Profile2ReportRepository profile2ReportRepository;
    private UserRepository userRepository;
    private ReportDefinitionRepository definitionRepository;
    private ReportQueryExecutor executor;
    private ReportParameterConverter converter;
    private ReportService service;
    private Report report;

    @BeforeEach
    void setUp() {
        reportRepository = mock(ReportRepository.class);
        profile2ReportRepository = mock(Profile2ReportRepository.class);
        userRepository = mock(UserRepository.class);
        definitionRepository = mock(ReportDefinitionRepository.class);
        executor = mock(ReportQueryExecutor.class);
        converter = new ReportParameterConverter();
        service = new ReportService(reportRepository, profile2ReportRepository, userRepository,
                new ReportDefinitionLoader(definitionRepository, new ReportDefinitionValidator(List.of())), converter, executor,
                new org.myorganization.template.core.config.ReportProperties());
        report = new Report();
        report.setId(REPORT_ID);
        report.setName("Users");
        report.setDescription("All users");
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(report));
        when(reportRepository.existsById(REPORT_ID)).thenReturn(true);
    }

    private void givenAccess(boolean granted) {
        Profile profile = new Profile();
        profile.setId(PROFILE_ID);
        User user = new User();
        user.setId(USER_ID);
        user.setProfile(profile);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(profile2ReportRepository.findByIdProfileId(PROFILE_ID))
                .thenReturn(granted ? List.of(new Profile2Report(profile, report)) : List.of());
    }

    private void givenStoredDefinition(String json) {
        ReportDefinition entity = new ReportDefinition();
        entity.setReport(report);
        entity.setSchemaVersion(1);
        entity.setDefinition(json);
        when(definitionRepository.findByReportId(REPORT_ID)).thenReturn(Optional.of(entity));
    }

    private static final String DEFINITION = """
            {"schemaVersion":1,
             "filters":[
               {"name":"from","label":"l.from","type":"DATE","required":true},
               {"name":"status","label":"l.status","type":"SELECT","options":["ACTIVE","LOCKED"]}],
             "query":{"language":"SQL","dataSource":"default",
               "text":"SELECT login AS login FROM t WHERE d >= :from AND (:status IS NULL OR s = :status)"},
             "columns":[{"field":"login","label":"Login","type":"STRING","sortable":true}]}
            """;

    private static ReportResultDTO result(List<ReportColumnDTO> columns, List<Map<String, Object>> rows) {
        return new ReportResultDTO(columns, rows, rows.size(), 1, rows.size(), 0);
    }

    private static ReportColumnDTO col(String field, String label) {
        return new ReportColumnDTO(field, label, ReportColumnType.STRING, false, false, null);
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    // ---------------------------------------------------------------- no definition

    @Test
    void execute_shouldReturnPlaceholderFlagged_whenReportHasNoDefinition() {
        // given
        givenAccess(true);
        when(definitionRepository.findByReportId(REPORT_ID)).thenReturn(Optional.empty());

        // when
        ReportResultDTO result = service.execute(REPORT_ID, USER_ID, Map.of(), PageRequest.of(0, 10));

        // then
        assertThat(result.withoutDefinition()).isTrue();
        assertThat(result.rows()).hasSize(1);
        assertThat(result.rows().get(0)).containsEntry("name", "Users");
        assertThat(result.columns()).extracting(ReportColumnDTO::field).containsExactly("id", "name", "description");
        verifyNoInteractions(executor);
    }

    @Test
    void getFilters_shouldReturnEmpty_whenReportHasNoDefinition() {
        givenAccess(true);
        when(definitionRepository.findByReportId(REPORT_ID)).thenReturn(Optional.empty());

        assertThat(service.getFilters(REPORT_ID, USER_ID)).isEmpty();
    }

    // ---------------------------------------------------------------- with definition

    @Test
    void getFilters_shouldReturnFiltersOfDefinition() {
        // given
        givenAccess(true);
        givenStoredDefinition(DEFINITION);

        // when
        List<ReportFilterDTO> filters = service.getFilters(REPORT_ID, USER_ID);

        // then
        assertThat(filters).extracting(ReportFilterDTO::name).containsExactly("from", "status");
        assertThat(filters.get(0).required()).isTrue();
        assertThat(filters.get(1).options()).containsExactly("ACTIVE", "LOCKED");
    }

    @Test
    void execute_shouldConvertFiltersAndDelegateToExecutor() {
        // given
        givenAccess(true);
        givenStoredDefinition(DEFINITION);
        ReportResultDTO expected = result(List.of(col("login", "Login")), List.of(row("login", "ana")));
        when(executor.execute(any(), any(), any(Pageable.class))).thenReturn(expected);
        Pageable pageable = PageRequest.of(1, 5);

        // when
        ReportResultDTO actual = service.execute(REPORT_ID, USER_ID, Map.of("from", "2026-01-31"), pageable);

        // then
        assertThat(actual).isSameAs(expected);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(executor).execute(any(ReportDefinitionDocument.class), params.capture(), any(Pageable.class));
        assertThat(params.getValue()).containsEntry("from", java.time.LocalDate.of(2026, 1, 31))
                .containsEntry("status", null);
    }

    @Test
    void execute_shouldFailWithoutRunningSql_whenAccessIsDenied() {
        // given (Property 6)
        givenAccess(false);
        givenStoredDefinition(DEFINITION);

        // when / then
        Map<String, Object> values = Map.of("from", "2026-01-31");
        PageRequest page = PageRequest.of(0, 10);

        assertThatThrownBy(() -> service.execute(REPORT_ID, USER_ID, values, page))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(executor);
    }

    @Test
    void execute_shouldFailWithoutRunningSql_whenMandatoryFilterIsMissing() {
        // given (Property 6)
        givenAccess(true);
        givenStoredDefinition(DEFINITION);

        // when / then
        Map<String, Object> values = new HashMap<>();
        PageRequest page = PageRequest.of(0, 10);

        assertThatThrownBy(() -> service.execute(REPORT_ID, USER_ID, values, page))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("from");
        verifyNoInteractions(executor);
    }

    @Test
    void execute_shouldFailWithoutRunningSql_whenFilterValueIsInvalid() {
        givenAccess(true);
        givenStoredDefinition(DEFINITION);

        Map<String, Object> values = Map.of("from", "2026-01-31", "status", "DELETED");
        PageRequest page = PageRequest.of(0, 10);

        assertThatThrownBy(() -> service.execute(REPORT_ID, USER_ID, values, page))
                .isInstanceOf(ValidationException.class);
        verifyNoInteractions(executor);
    }

    @Test
    void execute_shouldFail_whenStoredDefinitionIsNotValid() {
        givenAccess(true);
        givenStoredDefinition("{\"schemaVersion\":1}");

        Map<String, Object> values = Map.of();
        PageRequest page = PageRequest.of(0, 10);

        assertThatThrownBy(() -> service.execute(REPORT_ID, USER_ID, values, page))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(executor);
    }

    // ---------------------------------------------------------------- export CSV with definition

    @Test
    void export_shouldWriteCsvWithLabelsAndEscaping_forDefinedReport() {
        // given
        givenAccess(true);
        givenStoredDefinition(DEFINITION);
        List<ReportColumnDTO> columns = List.of(col("a", "Name, full"), col("b", "Note"), col("c", "Qty"));
        List<Map<String, Object>> rows = List.of(
                row("a", "Doe, John", "b", "say \"hi\"", "c", new BigDecimal("-5")),
                row("a", null, "b", "line1\nline2", "c", 3));
        when(executor.executeForExport(any(), any(), any(Sort.class))).thenReturn(result(columns, rows));

        // when
        String csv = new String(service.export(REPORT_ID, USER_ID, Map.of("from", "2026-01-31"), ExportFormat.CSV),
                StandardCharsets.UTF_8);

        // then
        assertThat(csv).isEqualTo("""
                \uFEFF"Name, full",Note,Qty\r
                "Doe, John","say \"\"hi\"\"\",-5\r
                ,"line1\nline2",3\r
                """);
    }

    @Test
    void export_shouldWriteUtf8WithBom_andConfiguredSeparator() {
        // given
        givenAccess(true);
        givenStoredDefinition(DEFINITION);
        ReportProperties props = new ReportProperties();
        props.setCsvSeparator(";");
        service = new ReportService(reportRepository, profile2ReportRepository, userRepository,
                new ReportDefinitionLoader(definitionRepository, new ReportDefinitionValidator(List.of())), converter, executor, props);
        List<ReportColumnDTO> columns = List.of(col("a", "Descripción"), col("b", "Nota"));
        List<Map<String, Object>> rows = List.of(row("a", "Año €", "b", "x;y"));
        when(executor.executeForExport(any(), any(), any(Sort.class))).thenReturn(result(columns, rows));

        // when
        byte[] bytes = service.export(REPORT_ID, USER_ID, Map.of("from", "2026-01-31"), ExportFormat.CSV);

        // then
        assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        assertThat(new String(bytes, StandardCharsets.UTF_8))
                .isEqualTo("\uFEFFDescripción;Nota\r\nAño €;\"x;y\"\r\n");
    }

    @Test
    void export_shouldNeutralizeFormulas_inTextCells_butKeepNegativeNumbers() {
        // given
        givenAccess(true);
        givenStoredDefinition(DEFINITION);
        List<ReportColumnDTO> columns = List.of(col("a", "=HYPERLINK(\"x\")"), col("b", "b"), col("c", "c"), col("d", "d"));
        List<Map<String, Object>> rows = List.of(
                row("a", "=cmd|' /C calc'!A0", "b", "+1+1", "c", "@SUM(A1)", "d", -7));
        when(executor.executeForExport(any(), any(), any(Sort.class))).thenReturn(result(columns, rows));

        // when
        String csv = new String(service.export(REPORT_ID, USER_ID, Map.of("from", "2026-01-31"), ExportFormat.CSV),
                StandardCharsets.UTF_8);

        // then
        String[] lines = csv.replace("\uFEFF", "").split("\r\n");
        assertThat(lines[0]).startsWith("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(lines[1]).isEqualTo("'=cmd|' /C calc'!A0,'+1+1,'@SUM(A1),-7");
    }

    @Test
    void export_shouldFailWithoutRunningSql_whenMandatoryFilterIsMissingOrAccessDenied() {
        // given (Property 6)
        givenStoredDefinition(DEFINITION);
        givenAccess(true);

        // when / then
        Map<String, Object> noValues = Map.of();
        Map<String, Object> values = Map.of("from", "2026-01-31");
        assertThatThrownBy(() -> service.export(REPORT_ID, USER_ID, noValues, ExportFormat.CSV))
                .isInstanceOf(ValidationException.class);
        givenAccess(false);
        assertThatThrownBy(() -> service.export(REPORT_ID, USER_ID, values, ExportFormat.CSV))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(executor);
    }

    @Test
    void export_shouldPropagateLimitError_fromExecutor() {
        givenAccess(true);
        givenStoredDefinition(DEFINITION);
        when(executor.executeForExport(any(), any(), any(Sort.class)))
                .thenThrow(new ValidationException("The export exceeds the maximum of 2 rows; refine the filters"));

        Map<String, Object> values = Map.of("from", "2026-01-31");

        assertThatThrownBy(() -> service.export(REPORT_ID, USER_ID, values, ExportFormat.CSV))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("maximum");
    }

    @Test
    void export_shouldRejectNonCsvFormats_forDefinedReport() {
        givenAccess(true);
        givenStoredDefinition(DEFINITION);

        Map<String, Object> values = Map.of("from", "2026-01-31");
        for (ExportFormat format : List.of(ExportFormat.TXT, ExportFormat.PDF, ExportFormat.XLSX)) {
            assertThatThrownBy(() -> service.export(REPORT_ID, USER_ID, values, format))
                    .isInstanceOf(ReportExportException.class);
        }
        verifyNoInteractions(executor);
    }
}
