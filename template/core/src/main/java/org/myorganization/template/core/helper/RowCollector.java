package org.myorganization.template.core.helper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Accumulates at most {@code maxRows} rows and flags {@code truncated} when any further row arrives.
 *
 * <p>Pure class with no JDBC or Spring dependency. The runner asks the driver for
 * {@code maxRows + 1} rows, so receiving one extra row is enough to know the result was cut.
 *
 * @param <T> row type
 */
public final class RowCollector<T> {

    private final int maxRows;
    private final List<T> rows = new ArrayList<>();
    private boolean truncated;

    /**
     * @param maxRows maximum number of rows to keep; must be at least 1
     */
    public RowCollector(int maxRows) {
        if (maxRows < 1) {
            throw new IllegalArgumentException("maxRows must be >= 1");
        }
        this.maxRows = maxRows;
    }

    /**
     * Adds a row if the limit has not been reached; otherwise marks the result as truncated.
     *
     * @param row the row to add
     * @return {@code true} if the row was kept, {@code false} if it was discarded
     */
    public boolean add(T row) {
        if (rows.size() < maxRows) {
            rows.add(row);
            return true;
        }
        truncated = true;
        return false;
    }

    /** Returns the kept rows, in arrival order, as an unmodifiable view. */
    public List<T> getRows() {
        return Collections.unmodifiableList(rows);
    }

    /** Returns {@code true} if at least one row arrived beyond {@code maxRows}. */
    public boolean isTruncated() {
        return truncated;
    }
}
