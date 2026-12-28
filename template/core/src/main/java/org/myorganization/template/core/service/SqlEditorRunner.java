package org.myorganization.template.core.service;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import javax.sql.DataSource;

import org.myorganization.template.core.config.SqlEditorProperties;
import org.myorganization.template.core.helper.RowCollector;
import org.myorganization.template.core.service.SqlEditorValidator.ValidatedStatement;
import org.myorganization.template.domain.dto.SqlExecutionResponseDTO;
import org.myorganization.template.domain.dto.SqlStatementError;
import org.myorganization.template.domain.dto.SqlStatementResult;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.enums.SqlStatementType;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Runs already validated SQL editor statements, in order, inside a single transaction on the
 * main {@link DataSource}.
 *
 * <p>Each statement uses a {@link Statement} with {@code setQueryTimeout}; queries also use
 * {@code setMaxRows(maxRows + 1)} so {@link RowCollector} can detect truncation. If any statement
 * fails or times out the whole transaction is rolled back and the response carries the previous
 * results with {@code rolledBack = true} plus the {@link SqlStatementError}.
 *
 * <p>Row values are serialized as: numbers and booleans as they are, dates and timestamps as
 * ISO-8601 UTC text, {@code byte[]} as {@code \x...} hexadecimal text, {@code null} as
 * {@code null} and anything else with {@code toString()}.
 *
 * <p>Audit and history are not written here; the orchestrating service does it outside this
 * transaction.
 */
@Slf4j
@Component
public class SqlEditorRunner {

    private static final int MAX_ERROR_LENGTH = 1000;
    private static final String SQLSTATE_QUERY_CANCELED = "57014";
    private static final String TIMEOUT_MESSAGE = "The statement exceeded the maximum execution time";
    private static final String GENERIC_MESSAGE = "The statement could not be executed";

    private final DataSource dataSource;
    private final SqlEditorProperties properties;
    private final TransactionTemplate transactionTemplate;

    /**
     * Spring constructor.
     *
     * @param dataSource the main application datasource
     * @param properties the {@code template.sql-editor.*} settings
     */
    public SqlEditorRunner(DataSource dataSource, SqlEditorProperties properties) {
        this.dataSource = dataSource;
        this.properties = properties;
        this.transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    /** Carries the failure of a statement out of the transaction callback to force the rollback. */
    private static final class StatementFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final transient SqlStatementError error;

        StatementFailure(SqlStatementError error, Throwable cause) {
            super(null, cause, false, false);
            this.error = error;
        }
    }

    /**
     * Executes the statements in one transaction.
     *
     * @param statements the validated statements, in script order
     * @return {@code SUCCESS} with every result after commit, or {@code FAILED} with the previous
     *         results marked as rolled back and the error of the failing statement
     */
    public SqlExecutionResponseDTO run(List<ValidatedStatement> statements) {
        long start = System.nanoTime();
        List<SqlStatementResult> results = new ArrayList<>();
        ValidatedStatement current = null;
        try {
            transactionTemplate.executeWithoutResult(tx -> {
                Connection connection = DataSourceUtils.getConnection(dataSource);
                try {
                    for (ValidatedStatement statement : statements) {
                        results.add(execute(connection, statement));
                    }
                } finally {
                    DataSourceUtils.releaseConnection(connection, dataSource);
                }
            });
            return new SqlExecutionResponseDTO(SqlExecutionStatus.SUCCESS, elapsedMs(start), results, null);
        } catch (StatementFailure failure) {
            return failed(start, results, failure.error);
        } catch (RuntimeException e) {
            // Failure outside a statement (for example, the commit): attribute it to the last statement.
            log.warn("SQL editor transaction failed", e);
            if (!statements.isEmpty()) {
                current = statements.get(Math.min(results.size(), statements.size() - 1));
            }
            SqlStatementError error = current == null ? new SqlStatementError(0, "", GENERIC_MESSAGE)
                    : new SqlStatementError(current.position(), current.sql(), GENERIC_MESSAGE);
            return failed(start, results, error);
        }
    }

    private SqlExecutionResponseDTO failed(long start, List<SqlStatementResult> results, SqlStatementError error) {
        List<SqlStatementResult> rolledBack = results.stream().map(SqlEditorRunner::markRolledBack).toList();
        return new SqlExecutionResponseDTO(SqlExecutionStatus.FAILED, elapsedMs(start), rolledBack, error);
    }

    private static SqlStatementResult markRolledBack(SqlStatementResult r) {
        return new SqlStatementResult(r.position(), r.statement(), r.type(), r.columns(), r.rows(),
                r.truncated(), r.affectedRows(), r.durationMs(), true);
    }

    private SqlStatementResult execute(Connection connection, ValidatedStatement statement) {
        long start = System.nanoTime();
        try (Statement jdbc = connection.createStatement()) {
            jdbc.setQueryTimeout(timeoutSeconds());
            if (statement.type() == SqlStatementType.QUERY) {
                int maxRows = properties.getMaxRows();
                jdbc.setMaxRows(maxRows + 1);
                try (ResultSet rs = jdbc.executeQuery(statement.sql())) {
                    return queryResult(statement, rs, maxRows, start);
                }
            }
            long affected = jdbc.executeLargeUpdate(statement.sql());
            return new SqlStatementResult(statement.position(), statement.sql(), SqlStatementType.UPDATE,
                    null, null, false, affected, elapsedMs(start), false);
        } catch (SQLException e) {
            throw new StatementFailure(
                    new SqlStatementError(statement.position(), statement.sql(), errorMessage(e)), e);
        }
    }

    private SqlStatementResult queryResult(ValidatedStatement statement, ResultSet rs, int maxRows, long startNanos)
            throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        int count = meta.getColumnCount();
        List<String> columns = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            columns.add(meta.getColumnLabel(i));
        }
        RowCollector<List<Object>> collector = new RowCollector<>(maxRows);
        while (rs.next()) {
            List<Object> row = new ArrayList<>(count);
            for (int i = 1; i <= count; i++) {
                row.add(serialize(rs.getObject(i), meta.getColumnTypeName(i)));
            }
            if (!collector.add(row)) {
                break;
            }
        }
        return new SqlStatementResult(statement.position(), statement.sql(), SqlStatementType.QUERY,
                columns, new ArrayList<>(collector.getRows()), collector.isTruncated(), null,
                elapsedMs(startNanos), false);
    }

    /** Serializes a column value following the design rules. */
    static Object serialize(Object value, String columnTypeName) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return nonFinite(value);
        }
        if (value instanceof Timestamp timestamp) {
            boolean withZone = columnTypeName != null && columnTypeName.toLowerCase().contains("tz");
            Instant instant = withZone ? timestamp.toInstant()
                    : timestamp.toLocalDateTime().toInstant(ZoneOffset.UTC);
            return instant.toString();
        }
        if (value instanceof OffsetDateTime offset) {
            return offset.toInstant().toString();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof Time time) {
            return time.toLocalTime().toString();
        }
        if (value instanceof byte[] bytes) {
            return "\\x" + HexFormat.of().formatHex(bytes);
        }
        return value.toString();
    }

    /** NaN and infinite values are not valid JSON numbers, so they are sent as text. */
    private static Object nonFinite(Object value) {
        if (value instanceof Double d && (d.isNaN() || d.isInfinite())) {
            return d.toString();
        }
        if (value instanceof Float f && (f.isNaN() || f.isInfinite())) {
            return f.toString();
        }
        return value;
    }

    private int timeoutSeconds() {
        Duration timeout = properties.getStatementTimeout();
        return (int) Math.max(1L, (timeout.toMillis() + 999L) / 1000L);
    }

    private static String errorMessage(SQLException e) {
        if (e instanceof SQLTimeoutException || SQLSTATE_QUERY_CANCELED.equals(rootState(e))) {
            return TIMEOUT_MESSAGE;
        }
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (message == null || message.isBlank()) {
            return GENERIC_MESSAGE;
        }
        return message.length() > MAX_ERROR_LENGTH ? message.substring(0, MAX_ERROR_LENGTH) : message;
    }

    private static String rootState(SQLException e) {
        String state = e.getSQLState();
        SQLException next = e.getNextException();
        while (state == null && next != null) {
            state = next.getSQLState();
            next = next.getNextException();
        }
        return state;
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
