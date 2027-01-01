package org.myorganization.template.core.helper.csv;

import java.nio.charset.StandardCharsets;
import java.time.temporal.TemporalAccessor;
import java.util.List;

import org.myorganization.template.domain.exception.ValidationException;

/**
 * Writes CSV files: UTF-8 with byte order mark (so Excel and Notepad on Windows detect the
 * encoding), configurable separator, CRLF line ends and protection against spreadsheet formula
 * injection.
 */
public final class CsvExporter {

    /** UTF-8 byte order mark. */
    public static final String BOM = "\uFEFF";

    private static final String LINE_END = "\r\n";

    private CsvExporter() {
    }

    /**
     * Writes the rows as a CSV file.
     *
     * @param rows    data rows
     * @param columns columns, in order
     * @param ctx     export settings
     * @param <D>     row type
     * @return the file content
     * @throws ValidationException if there are more rows than {@link CsvContext#maxRows()}
     */
    public static <D> byte[] write(List<D> rows, List<CsvColumn<D>> columns, CsvContext ctx) {
        checkSize(rows.size(), ctx);
        StringBuilder sb = new StringBuilder(BOM);
        sb.append(String.join(ctx.separator(),
                columns.stream().map(c -> escape(ctx.text(c.headerKey()), ctx.separator())).toList()))
                .append(LINE_END);
        for (D row : rows) {
            sb.append(String.join(ctx.separator(),
                    columns.stream().map(c -> cell(c.value().apply(row, ctx), ctx)).toList()))
                    .append(LINE_END);
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Rejects an export that exceeds the configured maximum.
     *
     * @param count number of rows to export
     * @param ctx   export settings
     * @throws ValidationException if {@code count} is greater than {@link CsvContext#maxRows()}
     */
    public static void checkSize(long count, CsvContext ctx) {
        if (count > ctx.maxRows()) {
            throw new ValidationException("The export has " + count + " rows, more than the maximum of "
                    + ctx.maxRows() + ". Refine the filters.");
        }
    }

    /**
     * Escapes a text field. Values starting with a spreadsheet formula trigger
     * ({@code = + - @}, tab or carriage return) are prefixed with a single quote so
     * Excel/Sheets treat them as text instead of executing them (CSV injection).
     * Values containing the separator, quotes or line breaks are quoted.
     *
     * @param value     the text, may be {@code null}
     * @param separator the field separator
     * @return the escaped field
     */
    public static String escape(String value, String separator) {
        if (value == null) {
            return "";
        }
        String text = value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        if (text.contains(separator) || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private static String cell(Object value, CsvContext ctx) {
        if (value == null) {
            return "";
        }
        if (value instanceof Boolean flag) {
            return ctx.text(Boolean.TRUE.equals(flag) ? "common.yes" : "common.no");
        }
        if (value instanceof Number) {
            return value.toString();
        }
        if (value instanceof TemporalAccessor temporal) {
            return ctx.dateTime(temporal);
        }
        return escape(value.toString(), ctx.separator());
    }
}
