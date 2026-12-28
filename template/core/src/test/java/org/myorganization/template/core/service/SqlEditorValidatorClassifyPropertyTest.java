package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.myorganization.template.core.helper.SqlDialect;
import org.myorganization.template.core.service.SqlEditorValidator.Classification;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 2: classification by first keyword.
 *
 * <p>The first keyword, ignoring leading whitespace and comments and the letter case, decides
 * the classification: SELECT / WITH are QUERY, INSERT / UPDATE / DELETE are UPDATE and any
 * other text is FORBIDDEN.
 *
 * <p><b>Validates: Requirements 3.3</b>
 */
class SqlEditorValidatorClassifyPropertyTest {

    private static final Set<String> KNOWN = Set.of("select", "with", "insert", "update", "delete");

    /** {@code classify} only uses the first keyword, so no query validator is needed. */
    private final SqlEditorValidator validator = new SqlEditorValidator(SqlDialect.POSTGRESQL, null);

    @Property(tries = 200)
    void queryKeywordsAreClassifiedAsQuery(@ForAll("queryStatements") String statement) {
        // given a statement starting with SELECT or WITH, with noise and random case
        // when
        Classification result = validator.classify(statement);

        // then
        assertThat(result).isEqualTo(Classification.QUERY);
    }

    @Property(tries = 200)
    void updateKeywordsAreClassifiedAsUpdate(@ForAll("updateStatements") String statement) {
        // given
        // when
        Classification result = validator.classify(statement);

        // then
        assertThat(result).isEqualTo(Classification.UPDATE);
    }

    @Property(tries = 200)
    void anyOtherStatementIsForbidden(@ForAll("otherStatements") String statement) {
        // given
        // when
        Classification result = validator.classify(statement);

        // then
        assertThat(result).isEqualTo(Classification.FORBIDDEN);
    }

    @Provide
    Arbitrary<String> queryStatements() {
        return statements(Arbitraries.of("select", "with"));
    }

    @Provide
    Arbitrary<String> updateStatements() {
        return statements(Arbitraries.of("insert", "update", "delete"));
    }

    @Provide
    Arbitrary<String> otherStatements() {
        Arbitrary<String> otherWords = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(12)
                .filter(w -> !KNOWN.contains(w.toLowerCase()));
        Arbitrary<String> words = Arbitraries.oneOf(
                otherWords,
                Arbitraries.of("drop", "truncate", "alter", "create", "grant", "call", "copy", "do", "set",
                        "selection", "updates", "withdraw"));
        // Comment-only or empty text has no keyword, so it is also forbidden
        Arbitrary<String> noKeyword = Combinators.combine(noise(), noise()).as((a, b) -> a + b);
        return Arbitraries.oneOf(statements(words), noKeyword);
    }

    private Arbitrary<String> statements(Arbitrary<String> keywords) {
        Arbitrary<String> cased = keywords.flatMap(k -> Arbitraries.of(true, false).list().ofSize(k.length())
                .map(flags -> randomCase(k, flags)));
        Arbitrary<String> rest = Arbitraries.of(" * from t", " into t values (1)", " t set a = 1", " from t",
                "\n x", "(1)", " ", "");
        return Combinators.combine(noise(), cased, rest).as((n, k, r) -> n + k + r);
    }

    /** Whitespace and well-formed comments that may precede the first keyword. */
    private Arbitrary<String> noise() {
        Arbitrary<String> piece = Arbitraries.oneOf(
                Arbitraries.of(" ", "\t", "\n", "\r\n"),
                Arbitraries.strings().alpha().numeric().withChars(' ').ofMaxLength(10)
                        .map(t -> "-- " + t + "\n"),
                Arbitraries.strings().alpha().numeric().withChars(' ', '\n').ofMaxLength(10)
                        .map(t -> "/* " + t + " */"));
        return piece.list().ofMaxSize(4).map(List::copyOf).map(l -> String.join("", l));
    }

    private static String randomCase(String word, List<Boolean> upper) {
        StringBuilder sb = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            sb.append(upper.get(i) ? Character.toUpperCase(c) : Character.toLowerCase(c));
        }
        return sb.toString();
    }
}
