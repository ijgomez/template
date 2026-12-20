package org.myorganization.template.domain.dto;

import java.util.List;
import org.myorganization.template.domain.enums.ReportFilterType;

/**
 * Filter declared in a report definition document.
 *
 * @param name         valid parameter identifier referenced in the query as {@code :name}
 * @param label        i18n key of the label
 * @param type         filter type
 * @param required     whether the filter is mandatory
 * @param options      fixed options (strings, also the bound value) for {@code SELECT} filters ({@code null} otherwise)
 * @param defaultValue optional default value
 */
public record FilterDef(
        String name,
        String label,
        ReportFilterType type,
        boolean required,
        List<String> options,
        String defaultValue
) {
}
