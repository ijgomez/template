package org.myorganization.template.domain.dto;

import java.util.List;

import org.myorganization.template.domain.enums.SqlExecutionStatus;

/**
 * Response of a SQL script execution.
 *
 * @param status     overall status
 * @param durationMs total duration in milliseconds
 * @param results    results of the executed statements
 * @param error      error of the failing statement, or {@code null}
 */
public record SqlExecutionResponseDTO(
        SqlExecutionStatus status,
        long durationMs,
        List<SqlStatementResult> results,
        SqlStatementError error
) {
}
