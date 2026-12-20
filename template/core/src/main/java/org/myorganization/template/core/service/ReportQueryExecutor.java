package org.myorganization.template.core.service;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.sql.DataSource;

import org.myorganization.template.core.config.ReportProperties;
import org.myorganization.template.core.helper.SqlDialect;
import org.myorganization.template.domain.dto.ColumnDef;
import org.myorganization.template.domain.dto.QueryDef;
import org.myorganization.template.domain.dto.ReportColumnDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.enums.ReportQueryLanguage;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Executes the query of a report definition against its named datasource (RF-3.2, RF-3.3,
 * RF-3.5).
 *
 * <p>Values are never interpolated into the SQL: they travel only as named parameters. The only
 * text added around the validated query is the wrapper produced by the {@link SqlDialect}, whose
 * {@code ORDER BY} comes from the {@code sortable} columns of the definition. The query is
 * validated again before running (defense in depth) and runs in a {@code readOnly} transaction
 * on the datasource of the report, not on the main one.
 */
@Slf4j
@Component
public class ReportQueryExecutor {

    private static final String COUNT_SQL_PREFIX = "SELECT COUNT(*) FROM (";
    private static final String COUNT_SQL_SUFFIX = ") AS report_count";

    private final ReportDataSourceRegistry registry;
    private final SqlQueryValidator validator;
    private final ReportProperties properties;
    private final Map<DataSource, TransactionTemplate> transactions = new ConcurrentHashMap<>();

    /**
     * Spring constructor.
     *
     * @param registry   the report datasources
     * @param validator  the SQL validator, applied again before executing
     * @param properties the {@code template.reports.*} settings
     */
    public ReportQueryExecutor(ReportDataSourceRegistry registry, SqlQueryValidator validator,
            ReportProperties properties) {
        this.registry = registry;
        this.validator = validator;
        this.properties = properties;
    }

    /**
     * Executes a report page and its total count.
     *
     * @param definition      the report definition
     * @param convertedParams the filter values already converted to Java types
     * @param pageable        the requested page (must be paged); its sort fields must be
     *                        {@code sortable} columns of the definition
     * @return the page of rows with column metadata
     * @throws ValidationException if the query is not valid or the sort field is not allowed
     */
    public ReportResultDTO execute(ReportDefinitionDocument definition,
            Map<String, Object> convertedParams, Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            throw new IllegalArgumentException("A paged request is required");
        }
        Prepared prepared = prepare(definition);
        String orderBy = buildOrderBy(definition, pageable.getSort());
        int size = pageable.getPageSize();
        long offset = pageable.getOffset();

        String pageSql = prepared.dialect().wrapPage(prepared.sql(), orderBy);
        String countSql = COUNT_SQL_PREFIX + prepared.sql() + COUNT_SQL_SUFFIX;
        Map<String, Object> pageParams = params(convertedParams);
        pageParams.put(SqlDialect.PARAM_LIMIT, size);
        pageParams.put(SqlDialect.PARAM_OFFSET, offset);
        Map<String, Object> countParams = params(convertedParams);

        return inTransaction(prepared.dataSource(), () -> {
            Long total = prepared.template().queryForObject(countSql, countParams, Long.class);
            long totalElements = total == null ? 0 : total;
            List<Map<String, Object>> rows = query(prepared.template(), pageSql, pageParams, definition);
            int totalPages = (int) ((totalElements + size - 1) / size);
            return new ReportResultDTO(columns(definition), rows, totalElements, totalPages, size,
                    pageable.getPageNumber());
        });
    }

    /**
     * Executes a report without pagination, limited to {@code template.reports.max-export-rows}
     * rows. Intended for exports.
     *
     * @param definition      the report definition
     * @param convertedParams the filter values already converted to Java types
     * @param sort            the requested order (only {@code sortable} columns); may be
     *                        {@code null} or unsorted
     * @return the rows (at most the configured maximum) with column metadata; {@code totalElements}
     *         is the number of returned rows
     * @throws ValidationException if the query is not valid, the sort field is not allowed or the
     *                             result has more rows than the configured maximum
     */
    public ReportResultDTO executeForExport(ReportDefinitionDocument definition,
            Map<String, Object> convertedParams, Sort sort) {
        Prepared prepared = prepare(definition);
        String orderBy = buildOrderBy(definition, sort);
        int maxRows = properties.getMaxExportRows();

        String sql = prepared.dialect().wrapPage(prepared.sql(), orderBy);
        Map<String, Object> queryParams = params(convertedParams);
        queryParams.put(SqlDialect.PARAM_LIMIT, maxRows + 1);
        queryParams.put(SqlDialect.PARAM_OFFSET, 0L);

        return inTransaction(prepared.dataSource(), () -> {
            List<Map<String, Object>> rows = query(prepared.template(), sql, queryParams, definition);
            if (rows.size() > maxRows) {
                log.warn("Report export exceeds the maximum of {} rows", maxRows);
                throw new ValidationException("The export exceeds the maximum of " + maxRows
                        + " rows; refine the filters");
            }
            return new ReportResultDTO(columns(definition), rows, rows.size(), 1, rows.size(), 0);
        });
    }

    private record Prepared(String sql, NamedParameterJdbcTemplate template, SqlDialect dialect,
            DataSource dataSource) {
    }

    private Prepared prepare(ReportDefinitionDocument definition) {
        QueryDef query = definition == null ? null : definition.query();
        if (query == null || query.text() == null || query.text().isBlank()) {
            throw new ValidationException("The report has no query");
        }
        if (query.language() == ReportQueryLanguage.HQL) {
            throw new ValidationException("HQL queries cannot be executed by this engine");
        }
        if (!validator.validate(query.text()).isEmpty()) {
            throw new ValidationException("The report query is not a valid read-only SELECT");
        }
        String name = query.dataSource() == null || query.dataSource().isBlank()
                ? ReportDataSourceRegistry.DEFAULT : query.dataSource();
        if (!registry.exists(name)) {
            throw new ValidationException("The report datasource is not configured");
        }
        NamedParameterJdbcTemplate template = registry.getTemplate(name);
        DataSource dataSource = template.getJdbcTemplate().getDataSource();
        // Trailing whitespace/comments after the query must not swallow the wrapper closing parenthesis.
        String sql = query.text().strip() + "\n";
        return new Prepared(sql, template, registry.getDialect(name), dataSource);
    }

    /** Builds the {@code ORDER BY} body from the whitelist of sortable columns. */
    private String buildOrderBy(ReportDefinitionDocument definition, Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return null;
        }
        Set<String> allowed = new HashSet<>();
        for (ColumnDef column : safeColumns(definition)) {
            if (column.sortable() && column.field() != null) {
                allowed.add(column.field());
            }
        }
        List<String> parts = new ArrayList<>();
        for (Sort.Order order : sort) {
            String field = order.getProperty();
            if (field == null || !allowed.contains(field)) {
                throw new ValidationException("Sorting by this field is not allowed");
            }
            // Unquoted on purpose: the field is whitelisted and matches ^[a-z_][a-z0-9_]*$
            // (ReportDefinitionValidator), and an unquoted identifier is folded like the
            // unquoted aliases of the query in every engine (lower case in PostgreSQL,
            // upper case in H2), whereas a quoted one would not be found in H2.
            parts.add(field + " " + (order.isAscending() ? "ASC" : "DESC"));
        }
        return String.join(", ", parts);
    }

    private List<Map<String, Object>> query(NamedParameterJdbcTemplate template, String sql,
            Map<String, Object> params, ReportDefinitionDocument definition) {
        List<String> fields = new ArrayList<>();
        for (ColumnDef column : safeColumns(definition)) {
            fields.add(column.field().toLowerCase(Locale.ROOT));
        }
        return template.query(sql, params, rs -> {
            return readRows(rs, fields);
        });
    }

    private List<Map<String, Object>> readRows(ResultSet rs, List<String> fields) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        Map<String, Integer> indexByLabel = new HashMap<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            indexByLabel.putIfAbsent(meta.getColumnLabel(i).toLowerCase(Locale.ROOT), i);
        }
        List<String> missing = fields.stream().filter(f -> !indexByLabel.containsKey(f)).toList();
        if (!missing.isEmpty()) {
            log.warn("Report result has no column for the declared fields {}; they will be null", missing);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (String field : fields) {
                Integer index = indexByLabel.get(field);
                row.put(field, index == null ? null : normalize(rs.getObject(index)));
            }
            rows.add(row);
        }
        return rows;
    }

    private static Object normalize(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return value;
    }

    private static List<ReportColumnDTO> columns(ReportDefinitionDocument definition) {
        List<ReportColumnDTO> result = new ArrayList<>();
        for (ColumnDef column : safeColumns(definition)) {
            result.add(new ReportColumnDTO(column.field().toLowerCase(Locale.ROOT), column.label(),
                    column.type(), column.sortable(), column.hidden(), column.width()));
        }
        return result;
    }

    private static List<ColumnDef> safeColumns(ReportDefinitionDocument definition) {
        return definition.columns() == null ? List.of()
                : definition.columns().stream().filter(c -> c != null && c.field() != null).toList();
    }

    private static Map<String, Object> params(Map<String, Object> converted) {
        return converted == null ? new HashMap<>() : new HashMap<>(converted);
    }

    /** Runs the work in a read-only transaction managed on the given (report) datasource. */
    private <T> T inTransaction(DataSource dataSource, java.util.function.Supplier<T> work) {
        TransactionTemplate template = transactions.computeIfAbsent(
                dataSource, key -> {
                    TransactionTemplate tx = new TransactionTemplate(
                            new DataSourceTransactionManager(dataSource));
                    tx.setReadOnly(true);
                    return tx;
                });
        return template.execute(status -> work.get());
    }
}
