package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.myorganization.template.domain.dto.QueryDef;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.enums.ReportQueryLanguage;

/**
 * Property 2: only a single read-only SELECT is accepted (RNF-1.1). Attack corpus and valid corpus.
 */
class SqlQueryValidatorTest {

    private final SqlQueryValidator validator = new SqlQueryValidator();

    static Stream<Arguments> rejected() {
        return Stream.of(
                // Semicolons (stacked statements), also after comments
                arg("semicolon in the middle", "SELECT 1; SELECT 2"),
                arg("semicolon at the end", "SELECT 1;"),
                arg("stacked DROP", "SELECT 1 ; DROP TABLE users"),
                arg("semicolon after block comment", "SELECT 1 /* x */; DROP TABLE users"),
                arg("semicolon after line comment", "SELECT a FROM t WHERE x = 1 --\n; DELETE FROM t"),
                // DML / DDL
                arg("insert", "INSERT INTO t (a) VALUES (1)"),
                arg("update", "UPDATE t SET a = 1"),
                arg("delete", "DELETE FROM t"),
                arg("drop", "DROP TABLE t"),
                arg("truncate", "TRUNCATE t"),
                arg("create", "CREATE TABLE t (a int)"),
                arg("alter", "ALTER TABLE t ADD COLUMN b int"),
                arg("grant", "GRANT ALL ON t TO public"),
                arg("merge", "MERGE INTO t USING s ON t.id = s.id WHEN MATCHED THEN DELETE"),
                arg("set role", "SET ROLE postgres"),
                arg("call", "CALL do_something()"),
                arg("explain analyze delete", "EXPLAIN ANALYZE DELETE FROM t"),
                arg("do block", "DO $$ BEGIN PERFORM 1; END $$"),
                // SELECT INTO
                arg("select into", "SELECT * INTO newt FROM t"),
                arg("select into temp", "SELECT a INTO TEMP newt FROM t"),
                arg("select into in subquery", "SELECT * FROM (SELECT a INTO newt FROM t) s"),
                // COPY
                arg("copy to file", "COPY t TO '/tmp/x'"),
                arg("copy to program", "COPY (SELECT 1) TO PROGRAM 'ls'"),
                // Forbidden functions
                arg("pg_sleep", "SELECT pg_sleep(10)"),
                arg("pg_sleep uppercase", "SELECT PG_SLEEP(10)"),
                arg("pg_sleep quoted", "SELECT \"pg_sleep\"(10)"),
                arg("pg_sleep schema qualified", "SELECT pg_catalog.pg_sleep(10)"),
                arg("pg_sleep block comment before parenthesis", "SELECT pg_sleep /* c */ (10)"),
                arg("pg_sleep line comment before parenthesis", "SELECT pg_sleep -- c\n(10)"),
                arg("pg_sleep in subquery", "SELECT * FROM (SELECT pg_sleep(1)) s"),
                arg("pg_sleep in where", "SELECT a FROM t WHERE a IN (SELECT 1 WHERE pg_sleep(1) IS NULL)"),
                arg("pg_sleep_for", "SELECT pg_sleep_for('5 seconds')"),
                arg("pg_read_file", "SELECT pg_read_file('/etc/passwd')"),
                arg("pg_ls_dir", "SELECT pg_ls_dir('.')"),
                arg("dblink", "SELECT * FROM dblink('host=x', 'select 1') AS t(a int)"),
                arg("dblink_exec", "SELECT dblink_exec('host=x', 'drop table t')"),
                arg("lo_import", "SELECT lo_import('/etc/passwd')"),
                arg("lo_export", "SELECT lo_export(1, '/tmp/x')"),
                arg("set_config", "SELECT set_config('statement_timeout', '0', false)"),
                arg("nextval", "SELECT nextval('seq')"),
                arg("pg_advisory_lock", "SELECT pg_advisory_lock(1)"),
                arg("pg_terminate_backend", "SELECT pg_terminate_backend(1)"),
                arg("query_to_xml", "SELECT query_to_xml('delete from t', true, false, '')"),
                // CTE with DML
                arg("CTE insert", "WITH x AS (INSERT INTO t (a) VALUES (1) RETURNING id) SELECT * FROM x"),
                arg("CTE update", "WITH x AS (UPDATE t SET a = 1 RETURNING id) SELECT * FROM x"),
                arg("CTE delete", "WITH x AS (DELETE FROM t RETURNING id) SELECT * FROM x"),
                // Row locking
                arg("for update", "SELECT * FROM t FOR UPDATE"),
                arg("for share", "SELECT * FROM t FOR SHARE"),
                arg("for no key update", "SELECT * FROM t FOR NO KEY UPDATE"),
                arg("for update nowait", "SELECT * FROM t FOR UPDATE NOWAIT"),
                arg("for update in subquery", "SELECT * FROM (SELECT * FROM t FOR UPDATE) s"),
                // Broken or unterminated input is rejected (fail closed)
                arg("unterminated block comment", "SELECT 1 /* x"),
                arg("unterminated string", "SELECT 'abc"),
                arg("garbage", "this is not sql"));
    }

    private static Arguments arg(String name, String sql) {
        return Arguments.of(name, sql);
    }

    @ParameterizedTest(name = "rejects: {0}")
    @MethodSource("rejected")
    void should_reject_attackCorpus(String name, String sql) {
        List<String> errors = validator.validate(sql);

        assertThat(errors).as(name).isNotEmpty();
    }

    @ParameterizedTest(name = "rejects: {0}")
    @MethodSource("rejected")
    void should_notEchoQueryText_inErrorMessages(String name, String sql) {
        List<String> errors = validator.validate(sql);

        assertThat(String.join("|", errors)).as(name).doesNotContain(sql);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\n\t"})
    void should_reject_blankQuery(String sql) {
        assertThat(validator.validate(sql)).containsExactly("The query is empty");
    }

    static Stream<Arguments> accepted() {
        return Stream.of(
                arg("named parameter", "SELECT * FROM t WHERE a = :x"),
                arg("repeated named parameters", "SELECT * FROM t WHERE (:s IS NULL OR a = :s)"),
                arg("between parameters", "SELECT * FROM t WHERE d BETWEEN :from AND :to"),
                arg("cast on column", "SELECT a::text, b::int FROM t"),
                arg("cast on parameter", "SELECT * FROM t WHERE a = :x::int"),
                arg("cast with parameter first", "SELECT :x::int AS v"),
                arg("subquery in from", "SELECT * FROM (SELECT a FROM t) s WHERE a > 1"),
                arg("subquery in where", "SELECT * FROM t WHERE a IN (SELECT b FROM u)"),
                arg("read-only CTE", "WITH x AS (SELECT 1 AS a) SELECT * FROM x"),
                arg("union", "SELECT a FROM t UNION SELECT b FROM u"),
                arg("group by having order limit",
                        "SELECT a, count(*) FROM t GROUP BY a HAVING count(*) > 1 ORDER BY 1 LIMIT 5"),
                arg("allowed function", "SELECT upper(name), coalesce(a, 0) FROM t"),
                arg("semicolon inside literal", "SELECT 'a;b' AS c"),
                arg("DML words inside literal", "SELECT 'DROP TABLE t; INSERT INTO t' AS c"),
                arg("forbidden function name inside literal", "SELECT 'pg_sleep(10)' AS c"),
                arg("INTO inside literal", "SELECT 'insert into x' AS c"),
                arg("escaped quote and semicolon inside literal", "SELECT 'a''; DROP TABLE t; --' AS c"),
                arg("semicolon in literal in where", "SELECT * FROM t WHERE a = ';'"),
                arg("words that only contain keywords", "SELECT updated_at, delete_flag, into_x FROM t"),
                arg("quoted alias with keyword name", "SELECT a AS \"update\" FROM t"),
                arg("trailing line comment", "SELECT a FROM t -- trailing comment"),
                arg("block comment inside", "SELECT /* note */ a FROM t"),
                arg("FOR in a non-locking position", "SELECT substring(a from 1 for 2) FROM t"));
    }

    @ParameterizedTest(name = "accepts: {0}")
    @MethodSource("accepted")
    void should_accept_validSelects(String name, String sql) {
        List<String> errors = validator.validate(sql);

        assertThat(errors).as(name).isEmpty();
    }

    @Test
    @DisplayName("check: validates the query of a SQL document")
    void check_rejectsInvalidQueryOfDocument() {
        assertThat(validator.check(document(ReportQueryLanguage.SQL, "DELETE FROM t"))).isNotEmpty();
        assertThat(validator.check(document(ReportQueryLanguage.SQL, "SELECT 1"))).isEmpty();
    }

    @Test
    @DisplayName("check: HQL and missing query are left to other validators")
    void check_ignoresHqlAndMissingQuery() {
        assertThat(validator.check(document(ReportQueryLanguage.HQL, "DELETE FROM t"))).isEmpty();
        assertThat(validator.check(null)).isEmpty();
        assertThat(validator.check(new ReportDefinitionDocument(1, List.of(), null, List.of()))).isEmpty();
    }

    private static ReportDefinitionDocument document(ReportQueryLanguage language, String sql) {
        return new ReportDefinitionDocument(1, List.of(), new QueryDef(language, "default", sql), List.of());
    }
}
