package org.myorganization.template.core.helper;

import java.util.Locale;
import java.util.Set;

/**
 * Per-engine strategy for report queries: wrapper pagination, forbidden functions and the
 * parser configuration used by {@code SqlQueryValidator}.
 *
 * <p>Only {@link #POSTGRESQL} exists in this iteration. Adding an engine means adding a
 * constant with its own pagination syntax and forbidden function list.
 */
public enum SqlDialect {

    /** PostgreSQL: {@code LIMIT/OFFSET} pagination and the PostgreSQL dangerous function list. */
    POSTGRESQL(
            Set.of(
                    // Delays and denial of service
                    "pg_sleep", "pg_sleep_for", "pg_sleep_until",
                    // Server file system access
                    "pg_read_file", "pg_read_binary_file", "pg_ls_dir", "pg_stat_file",
                    "pg_file_write", "pg_file_rename", "pg_file_unlink", "pg_file_sync",
                    // Execution of SQL passed as text
                    "query_to_xml", "query_to_xml_and_xmlschema", "query_to_xmlschema",
                    "cursor_to_xml", "cursor_to_xmlschema",
                    // Session, server and sequence state changes
                    "set_config", "nextval", "setval",
                    "pg_terminate_backend", "pg_cancel_backend", "pg_reload_conf",
                    "pg_rotate_logfile", "pg_switch_wal", "pg_create_restore_point",
                    "pg_logical_emit_message", "pg_notify",
                    // Large objects (file import/export and writes)
                    "lowrite", "lo_import", "lo_export"),
            Set.of("dblink", "lo_", "pg_advisory_", "pg_ls_", "pg_replication_slot_",
                    "pg_backup_", "pg_wal_replay_"));

    /** Named parameter bound to the page size by {@link #wrapPage(String, String)}. */
    public static final String PARAM_LIMIT = "__limit";

    /** Named parameter bound to the page offset by {@link #wrapPage(String, String)}. */
    public static final String PARAM_OFFSET = "__offset";

    private final Set<String> forbiddenFunctions;
    private final Set<String> forbiddenFunctionPrefixes;

    SqlDialect(Set<String> forbiddenFunctions, Set<String> forbiddenFunctionPrefixes) {
        this.forbiddenFunctions = forbiddenFunctions;
        this.forbiddenFunctionPrefixes = forbiddenFunctionPrefixes;
    }

    /**
     * Tells whether a function name is forbidden in report queries. The name is the last part
     * of a possibly schema-qualified name; the comparison ignores case.
     *
     * @param name the function name (without schema); {@code null} is not forbidden
     * @return {@code true} if the function must be rejected
     */
    public boolean isForbiddenFunction(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return forbiddenFunctions.contains(lower)
                || forbiddenFunctionPrefixes.stream().anyMatch(lower::startsWith);
    }

    /**
     * Wraps a query to sort and page it. The caller must bind {@link #PARAM_LIMIT} and
     * {@link #PARAM_OFFSET}.
     *
     * @param sql     the validated query
     * @param orderBy the already whitelisted {@code ORDER BY} body (without the keywords);
     *                {@code null} or blank for no ordering
     * @return the wrapped query
     */
    public String wrapPage(String sql, String orderBy) {
        StringBuilder wrapped = new StringBuilder("SELECT * FROM (").append(sql).append(") AS report_page");
        if (orderBy != null && !orderBy.isBlank()) {
            wrapped.append(" ORDER BY ").append(orderBy);
        }
        return wrapped.append(" LIMIT :").append(PARAM_LIMIT)
                .append(" OFFSET :").append(PARAM_OFFSET).toString();
    }
}
