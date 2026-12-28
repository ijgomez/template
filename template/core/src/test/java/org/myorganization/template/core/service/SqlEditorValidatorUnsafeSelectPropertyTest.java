package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.myorganization.template.core.helper.SqlDialect;
import org.myorganization.template.domain.exception.ValidationException;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 4: unsafe SELECT constructs are always rejected.
 *
 * <p>A generated SELECT to which INTO, FOR UPDATE, FOR SHARE, a CTE with INSERT / UPDATE /
 * DELETE, or a call to a function forbidden by the {@link SqlDialect} (also inside subqueries)
 * is added is rejected with a {@link ValidationException}. The validator is built with a real
 * {@link SqlQueryValidator}.
 *
 * <p><b>Validates: Requirements 3.6</b>
 */
class SqlEditorValidatorUnsafeSelectPropertyTest {

    private final SqlEditorValidator validator = new SqlEditorValidator(
            SqlDialect.POSTGRESQL, new SqlQueryValidator(SqlDialect.POSTGRESQL));

    @Property(tries = 200)
    void selectIntoIsRejected(@ForAll("identifiers") String column, @ForAll("identifiers") String table,
            @ForAll("identifiers") String target) {
        // given a SELECT ... INTO
        String sql = "SELECT " + column + " INTO " + target + " FROM " + table;
        // when / then
        assertRejected(sql);
    }

    @Property(tries = 200)
    void rowLockingIsRejected(@ForAll("baseSelects") String select,
            @ForAll("lockClauses") String lock) {
        // given a SELECT with FOR UPDATE / FOR SHARE
        // when / then
        assertRejected(select + " " + lock);
    }

    @Property(tries = 200)
    void dataModifyingCteIsRejected(@ForAll("baseSelects") String select,
            @ForAll("identifiers") String table, @ForAll("dmlBodies") String dml) {
        // given a CTE containing INSERT / UPDATE / DELETE in front of a SELECT
        String sql = "WITH cte AS (" + dml.replace("{t}", table) + ") " + select;
        // when / then
        assertRejected(sql);
    }

    @Property(tries = 200)
    void forbiddenFunctionIsRejectedAnywhere(@ForAll("identifiers") String column,
            @ForAll("identifiers") String table, @ForAll("forbiddenCalls") String call,
            @ForAll("placements") int placement) {
        // given a forbidden call in the select list, the WHERE clause or a subquery
        String sql = switch (placement) {
            case 0 -> "SELECT " + call + " AS r FROM " + table;
            case 1 -> "SELECT " + column + " FROM " + table + " WHERE " + column + " = " + call;
            case 2 -> "SELECT " + column + " FROM " + table + " WHERE " + column
                    + " IN (SELECT " + call + " FROM " + table + ")";
            default -> "SELECT * FROM (SELECT " + call + " AS r FROM " + table + ") sub";
        };
        // when / then
        assertRejected(sql);
    }

    private void assertRejected(String sql) {
        assertThatThrownBy(() -> validator.validate(sql, 1)).isInstanceOf(ValidationException.class);
    }

    @Provide
    Arbitrary<String> identifiers() {
        return Arbitraries.strings().withCharRange('a', 'z').ofMinLength(1).ofMaxLength(8)
                .map(s -> "c_" + s);
    }

    @Provide
    Arbitrary<String> baseSelects() {
        return Combinators.combine(identifiers(), identifiers(), Arbitraries.integers().between(0, 1000))
                .as((c, t, n) -> "SELECT " + c + " FROM " + t + " WHERE " + c + " > " + n);
    }

    @Provide
    Arbitrary<String> lockClauses() {
        return Arbitraries.of("FOR UPDATE", "FOR SHARE", "for update", "for share",
                "FOR UPDATE NOWAIT", "FOR SHARE SKIP LOCKED");
    }

    @Provide
    Arbitrary<String> dmlBodies() {
        return Arbitraries.of(
                "INSERT INTO {t} (a) VALUES (1) RETURNING a",
                "UPDATE {t} SET a = 1 RETURNING a",
                "DELETE FROM {t} WHERE a = 1 RETURNING a");
    }

    @Provide
    Arbitrary<String> forbiddenCalls() {
        return Arbitraries.of("pg_sleep(1)", "pg_read_file('x')", "nextval('s')", "setval('s', 1)",
                "set_config('a', 'b', false)", "pg_terminate_backend(1)", "pg_ls_dir('.')",
                "dblink('c', 'select 1')", "lo_import('x')", "pg_advisory_lock(1)", "PG_SLEEP(1)");
    }

    @Provide
    Arbitrary<Integer> placements() {
        return Arbitraries.integers().between(0, 3);
    }
}
