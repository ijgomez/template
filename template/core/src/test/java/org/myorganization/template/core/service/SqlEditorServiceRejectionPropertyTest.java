package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.ArrayList;
import java.util.List;

import org.myorganization.template.core.config.SqlEditorProperties;
import org.myorganization.template.core.helper.SqlDialect;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.exception.ValidationException;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 3: a rejection runs nothing.
 *
 * <p>For any script with at least one forbidden statement in any position, {@code execute}
 * throws a {@link ValidationException} that identifies the position of the first forbidden
 * statement, and the runner receives no calls.
 *
 * <p><b>Validates: Requirements 3.4</b>
 */
class SqlEditorServiceRejectionPropertyTest {

    private static final List<String> VALID = List.of(
            "INSERT INTO t (a) VALUES (1)",
            "UPDATE t SET a = 1 WHERE id = 2",
            "DELETE FROM t WHERE id = 3");

    private static final List<String> FORBIDDEN = List.of(
            "DROP TABLE t",
            "TRUNCATE t",
            "ALTER TABLE t ADD COLUMN b int",
            "CREATE TABLE x (a int)",
            "GRANT ALL ON t TO u",
            "CALL p()",
            "SET search_path = x",
            "UPDATE t SET a = 1 RETURNING a");

    /** A script as a list of statements plus the 1-based index of the first forbidden one. */
    record Script(List<String> statements, int firstForbidden) {
        String text() {
            return String.join(";\n", statements);
        }
    }

    @Property(tries = 150)
    void rejectedScriptExecutesNothing(@ForAll("scripts") Script script) {
        // given a script with a forbidden statement at an arbitrary position
        SqlEditorRunner runner = mock(SqlEditorRunner.class);
        AuditService auditService = mock(AuditService.class);
        SqlEditorHistoryService historyService = mock(SqlEditorHistoryService.class);
        SqlEditorService service = new SqlEditorService(new SqlEditorProperties(),
                new SqlEditorValidator(SqlDialect.POSTGRESQL, null), runner, auditService, historyService);

        // when / then it is rejected with the position of the first forbidden statement
        String text = script.text();
        assertThatThrownBy(() -> service.execute(text, "user"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Statement " + script.firstForbidden() + " rejected:");

        // and nothing was executed
        verifyNoInteractions(runner);
        verify(historyService).save(any(), any(), org.mockito.ArgumentMatchers.eq(SqlExecutionStatus.REJECTED),
                org.mockito.ArgumentMatchers.anyLong());
        verify(historyService, never()).save(any(), any(), org.mockito.ArgumentMatchers.eq(SqlExecutionStatus.SUCCESS),
                org.mockito.ArgumentMatchers.anyLong());
        assertThat(script.statements().get(script.firstForbidden() - 1)).isIn(FORBIDDEN);
    }

    @Provide
    Arbitrary<Script> scripts() {
        Arbitrary<List<String>> before = Arbitraries.of(VALID).list().ofMaxSize(5);
        Arbitrary<String> firstForbidden = Arbitraries.of(FORBIDDEN);
        // statements after the first forbidden one can be anything, valid or forbidden
        Arbitrary<List<String>> after = Arbitraries.oneOf(Arbitraries.of(VALID), Arbitraries.of(FORBIDDEN))
                .list().ofMaxSize(4);
        return Combinators.combine(before, firstForbidden, after).as((b, f, a) -> {
            List<String> all = new ArrayList<>(b);
            all.add(f);
            all.addAll(a);
            return new Script(all, b.size() + 1);
        });
    }
}
