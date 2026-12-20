package org.myorganization.template.domain.dto;

import java.util.List;
import java.util.Map;

/**
 * Paged result of a report execution.
 *
 * @param columns           column metadata
 * @param rows              rows keyed by {@code columns[].field}
 * @param totalElements     total number of rows
 * @param totalPages        total number of pages
 * @param size              effective page size
 * @param number            zero-based page number
 * @param withoutDefinition {@code true} when the report has no definition and the rows are the
 *                          placeholder data
 */
public record ReportResultDTO(
        List<ReportColumnDTO> columns,
        List<Map<String, Object>> rows,
        long totalElements,
        int totalPages,
        int size,
        int number,
        boolean withoutDefinition
) {

    /** Creates a result of a report that has a definition. */
    public ReportResultDTO(List<ReportColumnDTO> columns, List<Map<String, Object>> rows,
            long totalElements, int totalPages, int size, int number) {
        this(columns, rows, totalElements, totalPages, size, number, false);
    }
}
