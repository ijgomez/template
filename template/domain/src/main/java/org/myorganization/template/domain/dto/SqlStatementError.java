package org.myorganization.template.domain.dto;

/**
 * Error raised by a statement.
 *
 * @param position  1-based position of the failing statement
 * @param statement statement text
 * @param message   database error message, without stack trace
 */
public record SqlStatementError(
        int position,
        String statement,
        String message
) {
}
