package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.myorganization.template.core.config.ReportProperties;
import org.myorganization.template.core.helper.SqlDialect;
import org.myorganization.template.domain.dto.ColumnDef;
import org.myorganization.template.domain.dto.QueryDef;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.enums.ReportColumnType;
import org.myorganization.template.domain.enums.ReportQueryLanguage;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Unit tests of the executor with a mocked JDBC layer (no database): they verify the SQL text and
 * the bound parameters that reach JDBC and the mapping of the result set.
 */
class ReportQueryExecutorTest {

    private static final String QUERY =
            "SELECT u.login AS login, u.created_at AS created_at FROM template.users u WHERE u.login = :name";

    private NamedParameterJdbcTemplate template;
    private ReportDataSourceRegistry registry;
    private ReportProperties properties;
    private ReportQueryExecutor executor;

    @BeforeEach
    void setUp() throws SQLException {
        template = mock(NamedParameterJdbcTemplate.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(jdbc.getDataSource()).thenReturn(dataSource);
        when(template.getJdbcTemplate()).thenReturn(jdbc);
        registry = mock(ReportDataSourceRegistry.class);
        when(registry.exists("default")).thenReturn(true);
        when(registry.getTemplate("default")).thenReturn(template);
        when(registry.getDialect("default")).thenReturn(SqlDialect.POSTGRESQL);
        properties = new ReportProperties();
        executor = new ReportQueryExecutor(registry, new SqlQueryValidator(), properties);
        givenCount(0L);
        givenRows(List.of("login", "created_at"), List.of());
    }

    private static ColumnDef column(String field, boolean sortable) {
        return new ColumnDef(field, "label." + field, ReportColumnType.STRING, sortable, false, null);
    }

    private static ReportDefinitionDocument definition(String sql, ColumnDef... columns) {
        return new ReportDefinitionDocument(1, List.of(),
                new QueryDef(ReportQueryLanguage.SQL, "default", sql), List.of(columns));
    }

    private static ReportDefinitionDocument definition() {
        return definition(QUERY, column("login", true), column("created_at", false));
    }

    private void givenCount(Long total) {
        when(template.queryForObject(anyString(), anyMap(), eq(Long.class))).thenReturn(total);
    }

    /** Makes {@code template.query(sql, params, extractor)} read the given labels and rows. */
    @SuppressWarnings("unchecked")
    private void givenRows(List<String> labels, List<List<Object>> rows) {
        when(template.query(anyString(), anyMap(), any(ResultSetExtractor.class))).thenAnswer(invocation -> {
            ResultSetExtractor<Object> extractor = invocation.getArgument(2);
            return extractor.extractData(resultSet(labels, rows));
        });
    }

    private static ResultSet resultSet(List<String> labels, List<List<Object>> rows) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(meta.getColumnCount()).thenReturn(labels.size());
        for (int i = 0; i < labels.size(); i++) {
            when(meta.getColumnLabel(i + 1)).thenReturn(labels.get(i));
        }
        when(rs.getMetaData()).thenReturn(meta);
        int[] cursor = {-1};
        when(rs.next()).thenAnswer(inv -> ++cursor[0] < rows.size());
        when(rs.getObject(anyInt())).thenAnswer(inv -> rows.get(cursor[0]).get((int) inv.getArgument(0) - 1));
        return rs;
    }

    private static int anyInt() {
        return org.mockito.ArgumentMatchers.anyInt();
    }

    @SuppressWarnings("unchecked")
    private String capturePageSql(Map<String, Object>[] paramsOut) {
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(template).query(sql.capture(), params.capture(), any(ResultSetExtractor.class));
        paramsOut[0] = params.getValue();
        return sql.getValue();
    }

    // ---------------------------------------------------------------- sort whitelist (Property 3)

    @Test
    @SuppressWarnings("unchecked")
    void should_throwValidationException_withoutExecuting_when_sortFieldIsUnknown() {
        // given
        PageRequest page = PageRequest.of(0, 10, Sort.by("password"));

        ReportDefinitionDocument definition = definition();
        Map<String, Object> values = Map.of("name", "x");

        // when / then
        assertThatThrownBy(() -> executor.execute(definition, values, page))
                .isInstanceOf(ValidationException.class);
        verify(template, never()).queryForObject(anyString(), anyMap(), eq(Long.class));
        verify(template, never()).query(anyString(), anyMap(), any(ResultSetExtractor.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void should_throwValidationException_when_sortFieldIsNotSortable() {
        PageRequest page = PageRequest.of(0, 10, Sort.by("created_at"));
        ReportDefinitionDocument definition = definition();
        Map<String, Object> values = Map.of("name", "x");

        assertThatThrownBy(() -> executor.execute(definition, values, page))
                .isInstanceOf(ValidationException.class);
        verify(template, never()).query(anyString(), anyMap(), any(ResultSetExtractor.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void should_rejectSortInjection_and_notExecute() {
        PageRequest page = PageRequest.of(0, 10, Sort.by("login\"; DROP TABLE users; --"));
        ReportDefinitionDocument definition = definition();
        Map<String, Object> values = Map.of("name", "x");

        assertThatThrownBy(() -> executor.execute(definition, values, page))
                .isInstanceOf(ValidationException.class);
        verify(template, never()).query(anyString(), anyMap(), any(ResultSetExtractor.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void should_useQuotedOrderBy_when_sortFieldIsWhitelisted() {
        // given
        PageRequest page = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "login"));
        Map<String, Object>[] params = new Map[1];

        // when
        executor.execute(definition(), Map.of("name", "x"), page);

        // then
        assertThat(capturePageSql(params)).contains(" ORDER BY login DESC LIMIT :__limit OFFSET :__offset");
    }

    // ---------------------------------------------------------------- bound parameters (Property 1)

    @Test
    @SuppressWarnings("unchecked")
    void should_bindValuesAsParameters_and_neverInterpolateThem() {
        // given
        String hostile = "x' OR '1'='1'; DROP TABLE users; --";
        Map<String, Object> params = Map.of("name", hostile);
        Map<String, Object>[] page = new Map[1];

        // when
        executor.execute(definition(), params, PageRequest.of(0, 10));

        // then
        String pageSql = capturePageSql(page);
        assertThat(pageSql).doesNotContain(hostile).doesNotContain("DROP TABLE")
                .isEqualTo(SqlDialect.POSTGRESQL.wrapPage(QUERY + "\n", null));
        assertThat(page[0]).containsEntry("name", hostile);
        ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, Object>> countParams = ArgumentCaptor.forClass(Map.class);
        verify(template).queryForObject(countSql.capture(), countParams.capture(), eq(Long.class));
        assertThat(countSql.getValue()).doesNotContain(hostile);
        assertThat(countParams.getValue()).containsEntry("name", hostile);
    }

    // ---------------------------------------------------------------- COUNT and pagination

    @Test
    void should_runCountOverTheQuery_and_computeTotals() {
        // given
        givenCount(25L);
        ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);

        // when
        ReportResultDTO result = executor.execute(definition(), Map.of("name", "x"), PageRequest.of(0, 10));

        // then
        verify(template).queryForObject(countSql.capture(), anyMap(), eq(Long.class));
        assertThat(countSql.getValue()).startsWith("SELECT COUNT(*) FROM (SELECT u.login").endsWith(") AS report_count");
        assertThat(result.totalElements()).isEqualTo(25);
        assertThat(result.totalPages()).isEqualTo(3);
        assertThat(result.size()).isEqualTo(10);
    }

    @Test
    @SuppressWarnings("unchecked")
    void should_useZeroBasedPageNumber_and_offset() {
        // given
        Map<String, Object>[] params = new Map[1];

        // when
        ReportResultDTO result = executor.execute(definition(), Map.of("name", "x"), PageRequest.of(2, 10));

        // then
        capturePageSql(params);
        assertThat(result.number()).isEqualTo(2);
        assertThat(params[0]).containsEntry(SqlDialect.PARAM_LIMIT, 10).containsEntry(SqlDialect.PARAM_OFFSET, 20L);
    }

    @Test
    void should_returnZeroPages_when_countIsZero() {
        ReportResultDTO result = executor.execute(definition(), Map.of("name", "x"), PageRequest.of(0, 10));

        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
        assertThat(result.rows()).isEmpty();
    }

    @Test
    void should_requirePagedRequest() {
        ReportDefinitionDocument definition = definition();
        Map<String, Object> values = Map.of();
        org.springframework.data.domain.Pageable unpaged = org.springframework.data.domain.Pageable.unpaged();

        assertThatThrownBy(() -> executor.execute(definition, values, unpaged))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---------------------------------------------------------------- result mapping (Property 9)

    @Test
    void should_returnLowercaseKeys_and_normalizeDates() {
        // given
        LocalDateTime now = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
        givenRows(List.of("LOGIN", "Created_At"), List.<List<Object>>of(
                List.of("ana", Timestamp.valueOf(now)),
                List.of("bob", java.sql.Date.valueOf(LocalDate.of(2026, 1, 2)))));
        givenCount(2L);

        // when
        ReportResultDTO result = executor.execute(definition(), Map.of("name", "x"), PageRequest.of(0, 10));

        // then
        assertThat(result.columns()).extracting("field").containsExactly("login", "created_at");
        assertThat(result.rows()).hasSize(2);
        assertThat(result.rows().get(0)).containsOnlyKeys("login", "created_at")
                .containsEntry("login", "ana").containsEntry("created_at", now);
        assertThat(result.rows().get(1)).containsEntry("created_at", LocalDate.of(2026, 1, 2));
    }

    @Test
    void should_returnNull_when_declaredColumnIsMissingInResult() {
        // given
        givenRows(List.of("login"), List.<List<Object>>of(List.of("ana")));

        // when
        ReportResultDTO result = executor.execute(definition(), Map.of("name", "x"), PageRequest.of(0, 10));

        // then
        assertThat(result.rows().get(0)).containsOnlyKeys("login", "created_at")
                .containsEntry("login", "ana").containsEntry("created_at", null);
    }

    @Test
    void should_notExposeUndeclaredColumns() {
        // given
        givenRows(List.of("login", "created_at", "password_hash"),
                List.<List<Object>>of(List.of("ana", "x", "secret")));

        // when
        ReportResultDTO result = executor.execute(definition(), Map.of("name", "x"), PageRequest.of(0, 10));

        // then
        assertThat(result.rows().get(0)).doesNotContainKey("password_hash");
    }

    // ---------------------------------------------------------------- defense in depth

    @Test
    @SuppressWarnings("unchecked")
    void should_rejectNonSelectQuery_without_executing() {
        ReportDefinitionDocument bad = definition("DELETE FROM template.users", column("login", true));

        Map<String, Object> values = Map.of();
        PageRequest page = PageRequest.of(0, 10);

        assertThatThrownBy(() -> executor.execute(bad, values, page))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("DELETE"));
        verify(template, never()).query(anyString(), anyMap(), any(ResultSetExtractor.class));
    }

    @Test
    void should_rejectHqlAndMissingQuery() {
        ReportDefinitionDocument hql = new ReportDefinitionDocument(1, List.of(),
                new QueryDef(ReportQueryLanguage.HQL, "default", "select 1"), List.of());

        ReportDefinitionDocument blank = definition(" ");
        Map<String, Object> values = Map.of();
        PageRequest page = PageRequest.of(0, 10);

        assertThatThrownBy(() -> executor.execute(hql, values, page))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> executor.execute(blank, values, page))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void should_rejectUnknownDataSource() {
        ReportDefinitionDocument other = new ReportDefinitionDocument(1, List.of(),
                new QueryDef(ReportQueryLanguage.SQL, "other", "SELECT 1 AS a"), List.of(column("a", false)));

        Map<String, Object> values = Map.of();
        PageRequest page = PageRequest.of(0, 10);

        assertThatThrownBy(() -> executor.execute(other, values, page))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void should_useDefaultDataSource_when_notDeclared() {
        ReportDefinitionDocument noName = new ReportDefinitionDocument(1, List.of(),
                new QueryDef(null, null, "SELECT 1 AS a"), List.of(column("a", false)));

        executor.execute(noName, Map.of(), PageRequest.of(0, 10));

        verify(registry).getTemplate("default");
    }

    // ---------------------------------------------------------------- export limit

    @Test
    void should_failExport_when_rowsExceedLimit() {
        // given
        properties.setMaxExportRows(2);
        givenRows(List.of("login", "created_at"), List.<List<Object>>of(
                List.of("a", "1"), List.of("b", "2"), List.of("c", "3")));

        ReportDefinitionDocument definition = definition();
        Map<String, Object> values = Map.of("name", "x");
        Sort sort = Sort.unsorted();

        // when / then
        assertThatThrownBy(() -> executor.executeForExport(definition, values, sort))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("maximum of 2");
    }

    @Test
    @SuppressWarnings("unchecked")
    void should_export_when_rowsEqualLimit_and_ask_oneExtraRow() {
        // given
        properties.setMaxExportRows(2);
        givenRows(List.of("login", "created_at"), List.<List<Object>>of(List.of("a", "1"), List.of("b", "2")));
        Map<String, Object>[] params = new Map[1];

        // when
        ReportResultDTO result = executor.executeForExport(definition(), Map.of("name", "x"), Sort.by("login"));

        // then
        assertThat(result.rows()).hasSize(2);
        assertThat(result.totalElements()).isEqualTo(2);
        String sql = capturePageSql(params);
        assertThat(sql).contains("ORDER BY login ASC");
        assertThat(params[0]).containsEntry(SqlDialect.PARAM_LIMIT, 3).containsEntry(SqlDialect.PARAM_OFFSET, 0L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void should_rejectUnknownSort_inExport_withoutExecuting() {
        ReportDefinitionDocument definition = definition();
        Map<String, Object> values = Map.of("name", "x");
        Sort sort = Sort.by("nope");

        assertThatThrownBy(() -> executor.executeForExport(definition, values, sort))
                .isInstanceOf(ValidationException.class);
        verify(template, never()).query(anyString(), anyMap(), any(ResultSetExtractor.class));
    }
}
