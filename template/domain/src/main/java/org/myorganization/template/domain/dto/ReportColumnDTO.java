package org.myorganization.template.domain.dto;

import org.myorganization.template.domain.enums.ReportColumnType;

/**
 * Column metadata returned with a report result.
 *
 * @param field    row key (lower case alias)
 * @param label    i18n key of the header
 * @param type     column data type
 * @param sortable whether the column can be sorted
 * @param hidden   whether the column is hidden by default
 * @param width    optional CSS width
 */
public record ReportColumnDTO(
        String field,
        String label,
        ReportColumnType type,
        boolean sortable,
        boolean hidden,
        String width
) {
}
