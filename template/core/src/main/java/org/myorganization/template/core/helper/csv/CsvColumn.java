package org.myorganization.template.core.helper.csv;

import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Column of a CSV export.
 *
 * @param headerKey message key of the column header (translated with the export language)
 * @param value     extracts the cell value from a row; {@code null}, numbers, booleans (written as
 *                  yes/no), date-times and text are supported, anything else is written with {@code toString()}
 * @param <D>       row type
 */
public record CsvColumn<D>(String headerKey, BiFunction<D, CsvContext, Object> value) {

    /** Column whose value does not depend on the export settings. */
    public static <D> CsvColumn<D> of(String headerKey, Function<D, Object> value) {
        return new CsvColumn<>(headerKey, (row, ctx) -> value.apply(row));
    }
}
