package org.myorganization.template.domain.dto;

import java.time.OffsetDateTime;

import org.myorganization.template.domain.enums.SqlExecutionStatus;

/**
 * SQL editor history entry.
 *
 * @param id         entry id
 * @param sqlText    executed script
 * @param status     execution status
 * @param durationMs duration in milliseconds
 * @param createdAt  creation timestamp (UTC)
 */
public record SqlHistoryDTO(
        Long id,
        String sqlText,
        SqlExecutionStatus status,
        long durationMs,
        OffsetDateTime createdAt
) {
}
