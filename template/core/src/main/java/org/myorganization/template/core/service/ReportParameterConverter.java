package org.myorganization.template.core.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.myorganization.template.domain.dto.FilterDef;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.stereotype.Component;

/**
 * Converts the filter values sent by the client (usually strings) into the Java types
 * required by the filter declarations of a report definition.
 *
 * <p>Mapping: {@code TEXT} to {@link String}, {@code NUMBER} to {@link BigDecimal},
 * {@code DATE} to {@link LocalDate} (ISO-8601), {@code BOOLEAN} to {@link Boolean} and
 * {@code SELECT} to one of the declared options.
 *
 * <p>The result contains one entry per declared filter. Optional filters that are not
 * informed (and have no default value) are bound to {@code null}. Values supplied for
 * undeclared filters are ignored. Error messages name the filter but never echo the
 * supplied value.
 */
@Component
public class ReportParameterConverter {

    /**
     * Validates and converts the supplied values.
     *
     * @param filters the filter declarations (may be {@code null} or empty)
     * @param values  the client values by filter name (may be {@code null})
     * @return the typed parameters by filter name, in declaration order
     * @throws ValidationException if a mandatory filter is missing or a value cannot be converted
     */
    public Map<String, Object> convert(List<FilterDef> filters, Map<String, Object> values) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (filters == null || filters.isEmpty()) {
            return result;
        }
        List<String> missing = new ArrayList<>();
        List<String> invalid = new ArrayList<>();
        for (FilterDef filter : filters) {
            convertFilter(filter, values, result, missing, invalid);
        }
        if (!missing.isEmpty()) {
            throw new ValidationException("Missing mandatory filters: " + String.join(", ", missing));
        }
        if (!invalid.isEmpty()) {
            throw new ValidationException("Invalid filter values: " + String.join(", ", invalid));
        }
        return result;
    }

    private void convertFilter(FilterDef filter, Map<String, Object> values, Map<String, Object> result,
            List<String> missing, List<String> invalid) {
        String text = asText(values == null ? null : values.get(filter.name()));
        if (text == null) {
            text = blankToNull(filter.defaultValue());
        }
        if (text == null) {
            if (filter.required()) {
                missing.add(filter.name());
            }
            result.put(filter.name(), null);
            return;
        }
        try {
            result.put(filter.name(), convertValue(filter, text));
        } catch (IllegalArgumentException | DateTimeParseException e) {
            invalid.add(filter.name());
        }
    }

    private Object convertValue(FilterDef filter, String text) {
        return switch (filter.type()) {
            case TEXT -> text;
            case NUMBER -> new BigDecimal(text);
            case DATE -> LocalDate.parse(text);
            case BOOLEAN -> parseBoolean(text);
            case SELECT -> parseOption(filter, text);
        };
    }

    private static Boolean parseBoolean(String text) {
        if ("true".equalsIgnoreCase(text)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(text)) {
            return Boolean.FALSE;
        }
        throw new IllegalArgumentException("Not a boolean");
    }

    private static String parseOption(FilterDef filter, String text) {
        if (filter.options() == null || !filter.options().contains(text)) {
            throw new IllegalArgumentException("Not an allowed option");
        }
        return text;
    }

    private static String asText(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof BigDecimal number) {
            return number.toPlainString();
        }
        return blankToNull(raw.toString());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
