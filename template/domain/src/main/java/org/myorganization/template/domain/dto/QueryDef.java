package org.myorganization.template.domain.dto;

import org.myorganization.template.domain.enums.ReportQueryLanguage;

/**
 * Query section of a report definition document.
 *
 * @param language   query language ({@code SQL} when {@code null})
 * @param dataSource configured datasource name ({@code default} when {@code null})
 * @param text       query text with named parameters
 */
public record QueryDef(
        ReportQueryLanguage language,
        String dataSource,
        String text
) {
}
