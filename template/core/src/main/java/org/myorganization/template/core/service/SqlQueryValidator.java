package org.myorganization.template.core.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.myorganization.template.core.helper.SqlDialect;
import org.myorganization.template.domain.dto.QueryDef;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.enums.ReportQueryLanguage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.util.TablesNamesFinder;

/**
 * Accepts only a single read-only {@code SELECT} as a report query (RNF-1.1).
 *
 * <p>The primary validation parses the text with JSqlParser (named parameters {@code :name}
 * and the PostgreSQL cast {@code ::} are tolerated) and walks the syntax tree to reject
 * {@code SELECT ... INTO}, row locking ({@code FOR UPDATE/SHARE}), and forbidden functions
 * of the {@link SqlDialect}, including inside subqueries and CTEs. Text that the parser cannot
 * handle is rejected (fail closed), which covers DML/DDL, {@code COPY} and DML inside CTEs.
 *
 * <p>A lexical pass, aware of string literals, quoted identifiers and comments, adds defense
 * in depth: it rejects any {@code ;}, an unquoted {@code INTO}, forbidden function calls and
 * DML keywords opening a parenthesis (data-modifying CTE). It does not replace the parser.
 *
 * <p>Error messages never include the query text or parser messages; details go to the log.
 */
@Slf4j
@Component
public class SqlQueryValidator implements ReportDefinitionCheck {

    private static final Set<String> DML_KEYWORDS =
            Set.of("insert", "update", "delete", "merge", "truncate", "copy");

    private final SqlDialect dialect;

    /** Spring constructor: PostgreSQL is the only dialect in this iteration. */
    @Autowired
    public SqlQueryValidator() {
        this(SqlDialect.POSTGRESQL);
    }

    /**
     * Creates a validator for a dialect.
     *
     * @param dialect the engine dialect used for the forbidden function list
     */
    public SqlQueryValidator(SqlDialect dialect) {
        this.dialect = dialect;
    }

    @Override
    public List<String> check(ReportDefinitionDocument document) {
        QueryDef query = document == null ? null : document.query();
        if (query == null || query.language() == ReportQueryLanguage.HQL) {
            return List.of();
        }
        return validate(query.text());
    }

    /**
     * Validates a query text.
     *
     * @param sql the query text with optional named parameters
     * @return the error messages; empty if the query is a single read-only {@code SELECT}
     */
    public List<String> validate(String sql) {
        if (sql == null || sql.isBlank()) {
            return List.of("The query is empty");
        }
        Set<String> errors = new LinkedHashSet<>(lexicalErrors(tokenize(sql)));
        if (!errors.isEmpty()) {
            return new ArrayList<>(errors);
        }
        Statement statement = parseSingleStatement(sql, errors);
        if (statement != null) {
            analyze(statement, errors);
        }
        return new ArrayList<>(errors);
    }

    private Statement parseSingleStatement(String sql, Set<String> errors) {
        try {
            Statements statements = CCJSqlParserUtil.parseStatements(sql);
            if (statements.size() != 1) {
                errors.add("The query must contain a single statement");
                return null;
            }
            Statement statement = statements.get(0);
            if (!(statement instanceof Select)) {
                errors.add("Only SELECT queries are allowed");
                return null;
            }
            return statement;
        } catch (JSQLParserException | RuntimeException e) {
            log.debug("Report query rejected by the SQL parser: {}", e.getMessage());
            errors.add("The query is not a valid single SELECT");
            return null;
        }
    }

    private void analyze(Statement statement, Set<String> errors) {
        try {
            new SafetyVisitor(errors).getTables(statement);
        } catch (RuntimeException e) {
            log.debug("Report query rejected while analyzing its syntax tree", e);
            errors.add("The query uses unsupported syntax");
        }
    }

    private List<String> lexicalErrors(List<Token> tokens) {
        Set<String> errors = new LinkedHashSet<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token next = i + 1 < tokens.size() ? tokens.get(i + 1) : null;
            Token previous = i > 0 ? tokens.get(i - 1) : null;
            String error = lexicalError(tokens.get(i), previous, next);
            if (error != null) {
                errors.add(error);
            }
        }
        return new ArrayList<>(errors);
    }

    /** Returns the lexical violation of a token given its neighbours, or {@code null} if none. */
    private String lexicalError(Token token, Token previous, Token next) {
        if (token.kind() == Kind.UNTERMINATED_COMMENT) {
            return "The query has an unterminated comment";
        }
        if (token.kind() == Kind.SYMBOL && ";".equals(token.text())) {
            return "The query must not contain ';'";
        }
        if (token.kind() == Kind.WORD && "into".equalsIgnoreCase(token.text())) {
            return "SELECT ... INTO is not allowed";
        }
        if (token.kind() != Kind.SYMBOL && next != null && next.isSymbol('(')
                && dialect.isForbiddenFunction(token.text())) {
            return "The function " + token.text().toLowerCase(Locale.ROOT) + " is not allowed";
        }
        if (token.kind() == Kind.WORD && previous != null && previous.isSymbol('(')
                && DML_KEYWORDS.contains(token.text().toLowerCase(Locale.ROOT))) {
            return "Data-modifying statements are not allowed";
        }
        return null;
    }

    /** Splits the text into words, quoted identifiers and symbols, dropping literals and comments. */
    private static List<Token> tokenize(String sql) {
        List<Token> tokens = new ArrayList<>();
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (startsWith(sql, i, '-', '-')) {
                int end = sql.indexOf('\n', i);
                i = end < 0 ? n : end + 1;
            } else if (startsWith(sql, i, '/', '*')) {
                i = skipBlockComment(sql, i, tokens);
            } else if (c == '\'') {
                i = skipQuoted(sql, i, '\'');
            } else if (c == '"') {
                i = readQuotedIdentifier(sql, i, tokens);
            } else if (isWordPart(c)) {
                i = readWord(sql, i, tokens);
            } else {
                tokens.add(new Token(String.valueOf(c), Kind.SYMBOL));
                i++;
            }
        }
        return tokens;
    }

    private static boolean startsWith(String sql, int i, char first, char second) {
        return i + 1 < sql.length() && sql.charAt(i) == first && sql.charAt(i + 1) == second;
    }

    private static boolean isWordPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    /** Skips a block comment, recording a marker token if it is not closed; returns the next index. */
    private static int skipBlockComment(String sql, int i, List<Token> tokens) {
        int end = sql.indexOf("*/", i + 2);
        if (end < 0) {
            tokens.add(new Token("/*", Kind.UNTERMINATED_COMMENT));
            return sql.length();
        }
        return end + 2;
    }

    private static int readQuotedIdentifier(String sql, int i, List<Token> tokens) {
        int end = skipQuoted(sql, i, '"');
        String body = sql.substring(i + 1, Math.max(i + 1, end - 1));
        tokens.add(new Token(body.replace("\"\"", "\""), Kind.QUOTED));
        return end;
    }

    private static int readWord(String sql, int i, List<Token> tokens) {
        int j = i + 1;
        while (j < sql.length() && isWordPart(sql.charAt(j))) {
            j++;
        }
        tokens.add(new Token(sql.substring(i, j), Kind.WORD));
        return j;
    }

    /** Returns the index after the closing quote (doubled quotes escape); the length if unterminated. */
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

    private enum Kind { WORD, QUOTED, SYMBOL, UNTERMINATED_COMMENT }

    private record Token(String text, Kind kind) {
        boolean isSymbol(char symbol) {
            return kind == Kind.SYMBOL && text.length() == 1 && text.charAt(0) == symbol;
        }
    }

    /** Walks the whole syntax tree (subqueries, CTEs, joins, expressions) collecting violations. */
    private final class SafetyVisitor extends TablesNamesFinder<Void> {

        private final Set<String> errors;

        private SafetyVisitor(Set<String> errors) {
            this.errors = errors;
        }

        @Override
        public <S> Void visit(PlainSelect plainSelect, S context) {
            if ((plainSelect.getIntoTables() != null && !plainSelect.getIntoTables().isEmpty())
                    || plainSelect.getIntoTempTable() != null) {
                errors.add("SELECT ... INTO is not allowed");
            }
            checkLocking(plainSelect);
            return super.visit(plainSelect, context);
        }

        @Override
        public <S> Void visit(SetOperationList setOperationList, S context) {
            checkLocking(setOperationList);
            return super.visit(setOperationList, context);
        }

        @Override
        public <S> Void visit(ParenthesedSelect parenthesedSelect, S context) {
            checkLocking(parenthesedSelect);
            return super.visit(parenthesedSelect, context);
        }

        @Override
        public <S> Void visit(Function function, S context) {
            List<String> parts = function.getMultipartName();
            String name = parts == null || parts.isEmpty() ? function.getName() : parts.get(parts.size() - 1);
            if (name != null && dialect.isForbiddenFunction(name.replace("\"", ""))) {
                errors.add("The function " + name.replace("\"", "").toLowerCase(Locale.ROOT) + " is not allowed");
            }
            return super.visit(function, context);
        }

        private void checkLocking(Select select) {
            if (select.getForMode() != null || select.getForUpdateTable() != null) {
                errors.add("Row locking (FOR UPDATE/SHARE) is not allowed");
            }
        }
    }
}
