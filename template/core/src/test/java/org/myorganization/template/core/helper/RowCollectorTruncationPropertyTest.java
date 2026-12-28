package org.myorganization.template.core.helper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Property 5: row truncation.
 *
 * <p>For n >= 0 rows and a limit m >= 1, the collector keeps exactly min(n, m) rows, the first
 * ones in their original order, and flags truncated if and only if n > m.
 *
 * <p><b>Validates: Requirements 4.7, 4.8</b>
 */
class RowCollectorTruncationPropertyTest {

    @Property(tries = 200)
    void keepsFirstMinRowsInOrderAndFlagsTruncationOnlyWhenExceeded(
            @ForAll @IntRange(min = 0, max = 300) int n,
            @ForAll @IntRange(min = 1, max = 300) int m) {
        // given a collector with limit m
        RowCollector<Integer> collector = new RowCollector<>(m);
        List<Integer> input = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            input.add(i);
        }

        // when n rows are added
        input.forEach(collector::add);

        // then
        int expected = Math.min(n, m);
        assertThat(collector.getRows()).hasSize(expected);
        assertThat(collector.getRows()).containsExactlyElementsOf(input.subList(0, expected));
        assertThat(collector.isTruncated()).isEqualTo(n > m);
    }
}
