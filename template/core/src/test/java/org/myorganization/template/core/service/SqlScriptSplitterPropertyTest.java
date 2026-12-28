package org.myorganization.template.core.service;

import java.util.List;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property-based test for {@link SqlScriptSplitter}.
 *
 * <p><b>Property 1: Separación estable ante ruido.</b> Joining valid statements (which may hold
 * {@code ;} inside literals, quoted identifiers, dollar-quoted strings and comments) with
 * {@code ;} plus repeated {@code ;}, whitespace and stray comments yields the same list, in the
 * same order, without empty elements.
 *
 * <p><b>Validates: Requirements 3.1, 3.2</b></p>
 */
class SqlScriptSplitterPropertyTest {

    /** Fragments that are safe inside any quoted body and stress the tokenizer. */
    private static Arbitrary<String> body(String... extra) {
        Arbitrary<String> fragment = Arbitraries.of("a", "b", ";", " ", "--", "/*", "*/", ";;");
        Arbitrary<String> withExtra = extra.length == 0 ? fragment
                : Arbitraries.oneOf(fragment, Arbitraries.of(extra));
        return withExtra.list().ofMaxSize(6).map(l -> String.join("", l));
    }

    @Provide
    Arbitrary<String> statements() {
        Arbitrary<String> literal = body("''").map(b -> "'" + b + "'");
        Arbitrary<String> quotedIdentifier = body("\"\"").map(b -> "\"" + b + "\"");
        Arbitrary<String> dollar = body().map(b -> "$$" + b + "$$");
        Arbitrary<String> tagged = body().map(b -> "$tag$" + b + "$tag$");
        Arbitrary<String> word = Arbitraries.of("a", "b", "FROM", "t1", "=", ",");
        Arbitrary<String> blockComment = Arbitraries.of("/* ; */", "/* a;b /* ; */ */", "/* ' \" */");
        Arbitrary<String> lineComment = Arbitraries.of("-- ; x\n", "-- ' \"\n");
        Arbitrary<String> token = Arbitraries.oneOf(literal, quotedIdentifier, dollar, tagged, word,
                blockComment, lineComment);
        return token.list().ofMaxSize(5).map(l -> "SELECT " + String.join(" ", l) + " t");
    }

    /** Noise that only produces empty or comment-only segments. */
    @Provide
    Arbitrary<String> noise() {
        return Arbitraries.of(" ", "\n", "\t", ";", "/* c; */;", "-- c;\n;")
                .list().ofMaxSize(5).map(l -> String.join("", l));
    }

    @Property(tries = 100)
    void split_returnsSameStatements_whenNoiseIsInterleaved(@ForAll("scripts") Script script) {
        // given a script built from valid statements and separator noise
        // when
        List<String> result = SqlScriptSplitter.split(script.text());

        // then same list, same order, no empty elements
        assertThat(result).containsExactlyElementsOf(script.statements());
        assertThat(result).allSatisfy(s -> assertThat(s).isNotBlank());
    }

    @Provide
    Arbitrary<Script> scripts() {
        Arbitrary<List<String>> list = statements().list().ofMinSize(1).ofMaxSize(6);
        Arbitrary<List<String>> seps = noise().list().ofSize(7);
        return Combinators.combine(list, seps, noise(), noise()).as((stmts, separators, lead, trail) -> {
            StringBuilder sb = new StringBuilder(lead);
            for (int i = 0; i < stmts.size(); i++) {
                sb.append(stmts.get(i)).append(';').append(separators.get(i));
            }
            sb.append(trail);
            return new Script(sb.toString(), stmts);
        });
    }

    record Script(String text, List<String> statements) {
    }
}
