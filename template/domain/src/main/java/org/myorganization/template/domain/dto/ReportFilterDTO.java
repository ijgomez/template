package org.myorganization.template.domain.dto;

import java.util.List;

/**
 * Data Transfer Object for Report filter definition.
 *
 * @param name         filter name
 * @param type         filter type
 * @param required     whether the filter is required
 * @param label        i18n key of the label ({@code null} if not declared)
 * @param options      fixed options of a {@code SELECT} filter ({@code null} otherwise)
 * @param defaultValue optional default value
 */
public record ReportFilterDTO(
        String name,
        String type,
        boolean required,
        String label,
        List<String> options,
        String defaultValue
) {

    /** Creates a filter without label, options or default value. */
    public ReportFilterDTO(String name, String type, boolean required) {
        this(name, type, required, null, null, null);
    }
}
