package org.myorganization.template.domain.dto;

import org.myorganization.template.domain.enums.ReportColumnType;

/**
 * Column declared in a report definition document.
 *
 * @param field    query alias, matching {@code ^[a-z_][a-z0-9_]*$}
 * @param label    i18n key of the header
 * @param type     column data type
 * @param sortable whether the column can be used for ordering
 * @param hidden   whether the column is hidden by default
 * @param width    optional CSS width (e.g. {@code 180px})
 */
public record ColumnDef(
        String field,
        String label,
        ReportColumnType type,
        boolean sortable,
        boolean hidden,
        String width
) {
}
