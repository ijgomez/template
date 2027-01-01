package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a SQL script into statements by {@code ;}, ignoring separators found inside text
 * literals ({@code '...'}, including {@code E'...'} with backslash escapes), quoted identifiers
 * ({@code "..."}), dollar-quoted strings ({@code $tag$...$tag$}), line comments ({@code -- ...})
 * and block comments ({@code /* ... *}{@code /}, nestable as in PostgreSQL).
 *
 * <p>Empty statements and segments made only of comments are discarded. Each returned statement
 * is trimmed and has no trailing {@code ;}. Comments inside a statement are preserved. Pure
 * function with no state (RF-3.1, RF-3.2, RF-3.5).
 */
public final class SqlScriptSplitter {

    private SqlScriptSplitter() {
    }

    /**
     * @param script SQL text, may be {@code null}
     * @return the non-empty statements in order, never {@code null}
     */
    public static List<String> split(String script) {
        List<String> statements = new ArrayList<>();
        if (script == null || script.isEmpty()) {
            return statements;
        }
        int n = script.length();
        int start = 0;
        boolean hasCode = false;
        int i = 0;
        while (i < n) {
            char c = script.charAt(i);
            if (c == ';') {
                add(statements, script, start, i, hasCode);
                start = i + 1;
                hasCode = false;
                i++;
                continue;
            }
            if (!isCommentStart(script, i) && !Character.isWhitespace(c)) {
                hasCode = true;
            }
            i = skipToken(script, i, c);
        }
        add(statements, script, start, n, hasCode);
        return statements;
    }

    private static boolean isLineCommentStart(String s, int i) {
        return i + 1 < s.length() && s.charAt(i) == '-' && s.charAt(i + 1) == '-';
    }

    private static boolean isBlockCommentStart(String s, int i) {
        return i + 1 < s.length() && s.charAt(i) == '/' && s.charAt(i + 1) == '*';
    }

    private static boolean isCommentStart(String s, int i) {
        return isLineCommentStart(s, i) || isBlockCommentStart(s, i);
    }

    /** Returns the index after the comment, literal or quoted section starting at {@code i}, or {@code i + 1}. */
    private static int skipToken(String s, int i, char c) {
        if (isLineCommentStart(s, i)) {
            return skipLineComment(s, i);
        }
        if (isBlockCommentStart(s, i)) {
            return skipBlockComment(s, i);
        }
        return switch (c) {
            case '\'' -> skipQuoted(s, i, '\'', isEscapeString(s, i));
            case '"' -> skipQuoted(s, i, '"', false);
            case '$' -> skipDollarQuoted(s, i);
            default -> i + 1;
        };
    }

    private static void add(List<String> out, String script, int from, int to, boolean hasCode) {
        if (!hasCode) {
            return;
        }
        String statement = script.substring(from, to).strip();
        if (!statement.isEmpty()) {
            out.add(statement);
        }
    }

    private static int skipLineComment(String s, int i) {
        int n = s.length();
        int j = i + 2;
        while (j < n && s.charAt(j) != '\n' && s.charAt(j) != '\r') {
            j++;
        }
        return j;
    }

    private static int skipBlockComment(String s, int i) {
        int n = s.length();
        int depth = 1;
        int j = i + 2;
        while (j < n && depth > 0) {
            if (s.charAt(j) == '/' && j + 1 < n && s.charAt(j + 1) == '*') {
                depth++;
                j += 2;
            } else if (s.charAt(j) == '*' && j + 1 < n && s.charAt(j + 1) == '/') {
                depth--;
                j += 2;
            } else {
                j++;
            }
        }
        return j;
    }

    /** True when the quote at {@code i} is preceded by a standalone {@code E} or {@code e}. */
    private static boolean isEscapeString(String s, int i) {
        if (i == 0) {
            return false;
        }
        char prev = s.charAt(i - 1);
        if (prev != 'E' && prev != 'e') {
            return false;
        }
        return i == 1 || !isIdentifierPart(s.charAt(i - 2));
    }

    /** Returns the index after the closing quote; a doubled quote is an escaped quote. */
    private static int skipQuoted(String s, int i, char quote, boolean backslashEscapes) {
        int n = s.length();
        int j = i + 1;
        while (j < n) {
            char c = s.charAt(j);
            if (backslashEscapes && c == '\\') {
                j += 2;
            } else if (c == quote) {
                if (j + 1 < n && s.charAt(j + 1) == quote) {
                    j += 2;
                } else {
                    return j + 1;
                }
            } else {
                j++;
            }
        }
        return n;
    }

    private static int skipDollarQuoted(String s, int i) {
        int n = s.length();
        if (i > 0 && isIdentifierPart(s.charAt(i - 1))) {
            return i + 1;
        }
        int j = i + 1;
        if (j < n && s.charAt(j) != '$') {
            if (!isTagStart(s.charAt(j))) {
                return i + 1;
            }
            while (j < n && isIdentifierPart(s.charAt(j)) && s.charAt(j) != '$') {
                j++;
            }
        }
        if (j >= n || s.charAt(j) != '$') {
            return i + 1;
        }
        String tag = s.substring(i, j + 1);
        int close = s.indexOf(tag, j + 1);
        return close < 0 ? n : close + tag.length();
    }

    private static boolean isTagStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isIdentifierPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }
}
