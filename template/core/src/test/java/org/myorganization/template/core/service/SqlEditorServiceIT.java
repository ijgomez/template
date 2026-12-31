package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.config.SqlEditorProperties;
import org.myorganization.template.core.repository.AuditLogRepository;
import org.myorganization.template.domain.dto.SqlExecutionResponseDTO;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.myorganization.template.domain.dto.SqlStatementResult;
import org.myorganization.template.domain.entity.AuditLog;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.enums.SqlStatementType;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.jpa.repository.query.DeclaredQuery;
import org.springframework.data.jpa.repository.query.QueryEnhancerFactories;
import org.springframework.data.jpa.repository.query.QueryEnhancerFactory;
import org.springframework.data.jpa.repository.query.QueryEnhancerSelector;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration tests of {@link SqlEditorService} against a real PostgreSQL (Testcontainers).
 *
 * <p>Covers statement order, single transaction, rollback, commit, timeout with a heavy valid
 * query, row truncation, audit, history (including its survival to the rollback) and isolation
 * between users.
 *
 * <p><b>Validates: Requirements 4.1, 4.2, 4.3, 4.4, 4.5, 4.6, 4.8, 8.4, 8.5, 8.6, 10.3, 10.4,
 * 10.6, 12.5</b>
 *
 * <p>Skipped when Docker is not available.
 */
@SpringBootTest(classes = SqlEditorServiceIT.TestConfig.class, properties = {
        "template.sql-editor.max-rows=5",
        "template.sql-editor.statement-timeout=1s",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.main.banner-mode=off"
})
@Testcontainers(disabledWithoutDocker = true)
class SqlEditorServiceIT {

    @Container
    @SuppressWarnings("resource") // Testcontainers manages the lifecycle through @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("template_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    /** Minimal context: JPA over the core repositories plus the SQL editor services. */
    @Configuration
    @EnableAutoConfiguration
    @EntityScan("org.myorganization.template.domain.entity")
    @EnableJpaRepositories(basePackages = "org.myorganization.template.core.repository",
            queryEnhancerSelector = TestConfig.NativeQueryEnhancerSelector.class)
    @EnableConfigurationProperties(SqlEditorProperties.class)
    @Import({ SqlEditorService.class, SqlEditorRunner.class, SqlEditorValidator.class,
            SqlQueryValidator.class, SqlEditorHistoryService.class, AuditService.class,
            ParameterService.class })
    static class TestConfig {

        /**
         * Same selection as the webapp {@code NativeQueryEnhancerSelector}: JSqlParser is on the
         * core classpath and rejects the {@code {h-schema}} placeholder of native repository
         * queries, so native queries keep the regex based enhancer.
         */
        static class NativeQueryEnhancerSelector implements QueryEnhancerSelector {

            @Override
            public QueryEnhancerFactory select(DeclaredQuery query) {
                if (query.isNative()) {
                    return QueryEnhancerFactories.fallback();
                }
                return QueryEnhancerSelector.DEFAULT_SELECTOR.select(query);
            }
        }
    }

    private static final String USER_A = "it-user-a";
    private static final String USER_B = "it-user-b";

    @Autowired
    private SqlEditorService service;
    @Autowired
    private SqlEditorHistoryService historyService;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetState() {
        jdbc.execute("DROP TABLE IF EXISTS it_items");
        jdbc.execute("CREATE TABLE it_items (id integer PRIMARY KEY, name varchar(50) NOT NULL)");
        jdbc.execute("DELETE FROM sql_history");
        auditLogRepository.deleteAll();
    }

    private int countItems() {
        return jdbc.queryForObject("SELECT count(*) FROM it_items", Integer.class);
    }

    private List<AuditLog> editorAudit(String username) {
        return auditLogRepository.findAll().stream()
                .filter(a -> "SqlEditor".equals(a.getEntityName()) && username.equals(a.getUsername()))
                .toList();
    }

    private List<SqlHistoryDTO> history(String username) {
        return historyService.findByUser(username, PageRequest.of(0, 50)).getContent();
    }

    @Test
    void executesStatementsInOrderInOneTransactionAndCommits() {
        SqlExecutionResponseDTO response = service.execute(
                "INSERT INTO it_items (id, name) VALUES (1, 'a'); "
                        + "INSERT INTO it_items (id, name) VALUES (2, 'b'); "
                        + "SELECT id, name FROM it_items ORDER BY id; "
                        + "UPDATE it_items SET name = 'z' WHERE id = 2",
                USER_A);

        assertThat(response.status()).isEqualTo(SqlExecutionStatus.SUCCESS);
        assertThat(response.error()).isNull();
        assertThat(response.results()).extracting(SqlStatementResult::position).containsExactly(1, 2, 3, 4);
        assertThat(response.results()).extracting(SqlStatementResult::type).containsExactly(
                SqlStatementType.UPDATE, SqlStatementType.UPDATE, SqlStatementType.QUERY, SqlStatementType.UPDATE);
        assertThat(response.results().get(0).affectedRows()).isEqualTo(1L);
        // The SELECT sees the uncommitted INSERTs of the same transaction, in order.
        SqlStatementResult select = response.results().get(2);
        assertThat(select.columns()).containsExactly("id", "name");
        assertThat(select.rows()).hasSize(2);
        assertThat(select.rows().get(0).get(1)).isEqualTo("a");
        assertThat(select.rows().get(1).get(1)).isEqualTo("b");
        assertThat(response.results()).allMatch(r -> !r.rolledBack());
        // Committed after the whole script.
        assertThat(jdbc.queryForObject("SELECT name FROM it_items WHERE id = 2", String.class)).isEqualTo("z");
    }

    @Test
    void failingStatementRollsBackThePreviousOnes() {
        SqlExecutionResponseDTO response = service.execute(
                "INSERT INTO it_items (id, name) VALUES (1, 'a'); "
                        + "INSERT INTO it_items (id, name) VALUES (2, 'b'); "
                        + "INSERT INTO it_items (id, name) VALUES (1, 'dup'); "
                        + "INSERT INTO it_items (id, name) VALUES (3, 'c')",
                USER_A);

        assertThat(response.status()).isEqualTo(SqlExecutionStatus.FAILED);
        assertThat(response.error()).isNotNull();
        assertThat(response.error().position()).isEqualTo(3);
        assertThat(response.results()).hasSize(2);
        assertThat(response.results()).allMatch(SqlStatementResult::rolledBack);
        assertThat(countItems()).isZero();
    }

    @Test
    void statementTimeoutRollsBackAndReportsTimeout() {
        long start = System.nanoTime();
        SqlExecutionResponseDTO response = service.execute(
                "INSERT INTO it_items (id, name) VALUES (1, 'a'); "
                        + "SELECT count(*) FROM generate_series(1, 2000000000)",
                USER_A);
        long elapsedSeconds = (System.nanoTime() - start) / 1_000_000_000L;

        assertThat(response.status()).isEqualTo(SqlExecutionStatus.FAILED);
        assertThat(response.error().position()).isEqualTo(2);
        assertThat(response.error().message()).contains("maximum execution time");
        assertThat(response.results()).hasSize(1);
        assertThat(response.results().get(0).rolledBack()).isTrue();
        assertThat(elapsedSeconds).isLessThan(20L);
        assertThat(countItems()).isZero();
    }

    @Test
    void queryResultIsTruncatedAtMaxRows() {
        SqlExecutionResponseDTO response = service.execute("SELECT * FROM generate_series(1, 20)", USER_A);

        assertThat(response.status()).isEqualTo(SqlExecutionStatus.SUCCESS);
        SqlStatementResult result = response.results().get(0);
        assertThat(result.rows()).hasSize(5);
        assertThat(result.truncated()).isTrue();
    }

    @Test
    void queryWithinLimitIsNotTruncated() {
        SqlExecutionResponseDTO response = service.execute("SELECT * FROM generate_series(1, 5)", USER_A);

        SqlStatementResult result = response.results().get(0);
        assertThat(result.rows()).hasSize(5);
        assertThat(result.truncated()).isFalse();
    }

    @Test
    void rejectedScriptExecutesNothingAndIsRecorded() {
        assertThatThrownBy(() -> service.execute(
                "INSERT INTO it_items (id, name) VALUES (1, 'a'); DROP TABLE it_items", USER_A))
                .isInstanceOf(ValidationException.class);

        assertThat(countItems()).isZero();
        assertThat(history(USER_A)).hasSize(1);
        assertThat(history(USER_A).get(0).status()).isEqualTo(SqlExecutionStatus.REJECTED);
        assertThat(editorAudit(USER_A)).hasSize(1);
        assertThat(editorAudit(USER_A).get(0).getDetailKey()).isEqualTo("audit.sqlEditor.execution");
        assertThat(editorAudit(USER_A).get(0).getDetailArgs()).startsWith("[\"REJECTED\"");
    }

    @Test
    void successWritesAuditAndHistoryWithoutReturnedRows() {
        String sql = "INSERT INTO it_items (id, name) VALUES (1, 'secret-value'); SELECT name FROM it_items";
        service.execute(sql, USER_A);

        List<AuditLog> audit = editorAudit(USER_A);
        assertThat(audit).hasSize(1);
        AuditLog entry = audit.get(0);
        assertThat(entry.getOperationType()).isEqualTo(OperationType.EXECUTE);
        assertThat(entry.getSection()).isEqualTo(AuditSection.SYSTEM);
        assertThat(entry.getDetailKey()).isEqualTo("audit.sqlEditor.execution");
        assertThat(entry.getDetailArgs()).isEqualTo("[\"SUCCESS\",\"" + sql + "\"]");
        List<SqlHistoryDTO> entries = history(USER_A);
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).status()).isEqualTo(SqlExecutionStatus.SUCCESS);
        assertThat(entries.get(0).sqlText()).isEqualTo(sql);
        assertThat(entry.getEntityId()).isEqualTo(String.valueOf(entries.get(0).id()));
    }

    @Test
    void auditAndHistorySurviveTheRollback() {
        String sql = "INSERT INTO it_items (id, name) VALUES (1, 'a'); INSERT INTO it_items (id, name) VALUES (1, 'b')";
        SqlExecutionResponseDTO response = service.execute(sql, USER_A);

        assertThat(response.status()).isEqualTo(SqlExecutionStatus.FAILED);
        assertThat(countItems()).isZero();
        assertThat(history(USER_A)).hasSize(1);
        assertThat(history(USER_A).get(0).status()).isEqualTo(SqlExecutionStatus.FAILED);
        assertThat(editorAudit(USER_A)).hasSize(1);
        assertThat(editorAudit(USER_A).get(0).getDetailKey()).isEqualTo("audit.sqlEditor.execution");
        assertThat(editorAudit(USER_A).get(0).getDetailArgs()).startsWith("[\"FAILED\"");
    }

    @Test
    void historyIsIsolatedBetweenUsers() {
        service.execute("SELECT 1", USER_A);
        service.execute("SELECT 2", USER_B);

        List<SqlHistoryDTO> historyA = history(USER_A);
        List<SqlHistoryDTO> historyB = history(USER_B);
        assertThat(historyA).extracting(SqlHistoryDTO::sqlText).containsExactly("SELECT 1");
        assertThat(historyB).extracting(SqlHistoryDTO::sqlText).containsExactly("SELECT 2");

        Long idOfA = historyA.get(0).id();
        assertThatThrownBy(() -> historyService.deleteOwn(idOfA, USER_B))
                .isInstanceOf(EntityNotFoundException.class);
        assertThat(history(USER_A)).hasSize(1);

        historyService.deleteOwn(idOfA, USER_A);
        assertThat(history(USER_A)).isEmpty();
        assertThat(history(USER_B)).hasSize(1);
    }
}
