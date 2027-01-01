package org.myorganization.template.core.helper;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Minimal extractor of named parameters ({@code :name}) from SQL text. Stateless and pure.
 *
 * <p>Ignores string literals ({@code '...'} with {@code ''} escapes), quoted identifiers
 * ({@code "..."}), line ({@code --}) and block ({@code /* *}{@code /}) comments, and the PostgreSQL
 * cast operator {@code ::}. It is not a SQL parser: the full syntactic validation of the
 * query belongs to {@code SqlQueryValidator}.
 */
public final class SqlNamedParameterExtractor {

    private SqlNamedParameterExtractor() {
    }

    /**
     * Extracts the distinct parameter names, in order of first appearance.
     *
     * @param sql the SQL text (may be {@code null})
     * @return the parameter names without the leading colon; never {@code null}
     */
    public static Set<String> extract(String sql) {
        Set<String> names = new LinkedHashSet<>();
        if (sql == null) {
            return names;
        }
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            if (c == '\'' || c == '"') {
                i = skipQuoted(sql, i, c);
            } else if (startsWith(sql, i, '-', '-')) {
                i = skipLineComment(sql, i);
            } else if (startsWith(sql, i, '/', '*')) {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
            } else if (c == ':') {
                i = readParameter(sql, i, names);
            } else {
                i++;
            }
        }
        return names;
    }

    private static boolean startsWith(String sql, int i, char first, char second) {
        return i + 1 < sql.length() && sql.charAt(i) == first && sql.charAt(i + 1) == second;
    }

    /** Handles a {@code :} at {@code i}: records the parameter name, if any, and returns the next index. */
    private static int readParameter(String sql, int i, Set<String> names) {
        int n = sql.length();
        if (i + 1 >= n) {
            return i + 1;
        }
        char next = sql.charAt(i + 1);
        if (next == ':') {
            return i + 2;
        }
        if (!isStart(next)) {
            return i + 1;
        }
        int j = i + 2;
        while (j < n && isPart(sql.charAt(j))) {
            j++;
        }
        names.add(sql.substring(i + 1, j));
        return j;
    }

    private static int skipQuoted(String sql, int start, char quote) {
        int n = sql.length();
        int i = start + 1;
        while (i < n) {
            if (sql.charAt(i) == quote) {
                if (i + 1 < n && sql.charAt(i + 1) == quote) {
                    i += 2;
                    continue;
                }
                return i + 1;
            }
            i++;
        }
        return n;
    }

    private static int skipLineComment(String sql, int start) {
        int end = sql.indexOf('\n', start);
        return end < 0 ? sql.length() : end + 1;
    }

    private static boolean isStart(char c) {
        return c == '_' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isPart(char c) {
        return isStart(c) || (c >= '0' && c <= '9');
    }
}
