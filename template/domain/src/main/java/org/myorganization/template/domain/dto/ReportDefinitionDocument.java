package org.myorganization.template.domain.dto;

import java.util.List;

/**
 * JSON document that defines the filters, query and columns of a report.
 *
 * @param schemaVersion document schema version
 * @param filters       declared filters
 * @param query         query definition
 * @param columns       result columns
 */
public record ReportDefinitionDocument(
        int schemaVersion,
        List<FilterDef> filters,
        QueryDef query,
        List<ColumnDef> columns
) {
}
