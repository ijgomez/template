package org.myorganization.template.domain.dto;

import java.util.List;

import org.myorganization.template.domain.enums.SqlStatementType;

/**
 * Result of a single executed statement.
 *
 * @param position     1-based position of the statement in the script
 * @param statement    statement text
 * @param type         statement type
 * @param columns      column names (queries only)
 * @param rows         returned rows, at most the configured maximum (queries only)
 * @param truncated    whether more rows existed than returned
 * @param affectedRows affected rows (updates only)
 * @param durationMs   statement duration in milliseconds
 * @param rolledBack   whether the statement was rolled back
 */
public record SqlStatementResult(
        int position,
        String statement,
        SqlStatementType type,
        List<String> columns,
        List<List<Object>> rows,
        boolean truncated,
        Long affectedRows,
        long durationMs,
        boolean rolledBack
) {
}
