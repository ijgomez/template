package org.myorganization.template.core.service;

import java.util.List;
import java.util.Locale;

import org.myorganization.template.core.helper.SqlDialect;
import org.myorganization.template.domain.enums.SqlStatementType;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.util.TablesNamesFinder;

/**
 * Validates one statement of a SQL editor script.
 *
 * <p>The statement is classified by its first keyword, ignoring comments and case:
 * {@code SELECT} and {@code WITH} are queries (delegated to {@link SqlQueryValidator}),
 * {@code INSERT}, {@code UPDATE} and {@code DELETE} are updates, and anything else is forbidden.
 * Updates are parsed with JSqlParser; {@code RETURNING} and the forbidden functions of the
 * {@link SqlDialect} (also in subqueries) are rejected. Text the parser cannot analyze is
 * rejected (fail closed).
 *
 * <p>Error messages are generic and never include the statement text or parser messages;
 * details go to the debug log.
 */
@Slf4j
@Component
public class SqlEditorValidator {

    private final SqlDialect dialect;
    private final SqlQueryValidator queryValidator;

    /**
     * Spring constructor: PostgreSQL is the only dialect in this iteration.
     *
     * @param queryValidator the validator used for {@code SELECT} statements
     */
    @Autowired
    public SqlEditorValidator(SqlQueryValidator queryValidator) {
        this(SqlDialect.POSTGRESQL, queryValidator);
    }

    /**
     * Creates a validator for a dialect.
     *
     * @param dialect        the engine dialect used for the forbidden function list
     * @param queryValidator the validator used for {@code SELECT} statements
     */
    public SqlEditorValidator(SqlDialect dialect, SqlQueryValidator queryValidator) {
        this.dialect = dialect;
        this.queryValidator = queryValidator;
    }

    /** A statement accepted by the validator. */
    public record ValidatedStatement(int position, String sql, SqlStatementType type) {
    }

    /** Result of classifying a statement by its first keyword. */
    enum Classification { QUERY, UPDATE, FORBIDDEN }

    /**
     * Validates a statement.
     *
     * @param statement the statement text, without the final {@code ;}
     * @param position  the 1-based position of the statement in the script
     * @return the validated statement with its type
     * @throws ValidationException if the statement is forbidden or cannot be analyzed
     */
    public ValidatedStatement validate(String statement, int position) {
        return switch (classify(statement)) {
            case QUERY -> validateQuery(statement, position);
            case UPDATE -> validateUpdate(statement, position);
            case FORBIDDEN -> throw reject(position, "Only SELECT, INSERT, UPDATE and DELETE statements are allowed");
        };
    }

    /**
     * Classifies a statement by its first keyword, ignoring comments and case.
     *
     * @param statement the statement text
     * @return the classification
     */
    public Classification classify(String statement) {
        String keyword = firstKeyword(statement);
        return switch (keyword) {
            case "select", "with" -> Classification.QUERY;
            case "insert", "update", "delete" -> Classification.UPDATE;
            default -> Classification.FORBIDDEN;
        };
    }

    private ValidatedStatement validateQuery(String statement, int position) {
        List<String> errors = queryValidator.validate(statement);
        if (!errors.isEmpty()) {
            log.debug("SQL editor statement {} rejected: {}", position, errors);
            throw reject(position, errors.get(0));
        }
        return new ValidatedStatement(position, statement, SqlStatementType.QUERY);
    }

    private ValidatedStatement validateUpdate(String statement, int position) {
        Statement parsed = parseSingleStatement(statement, position);
        if (!(parsed instanceof Insert || parsed instanceof Update || parsed instanceof Delete)) {
            throw reject(position, "Only SELECT, INSERT, UPDATE and DELETE statements are allowed");
        }
        if (hasReturning(parsed)) {
            throw reject(position, "RETURNING is not allowed");
        }
        checkNoForbiddenFunction(parsed, position);
        return new ValidatedStatement(position, statement, SqlStatementType.UPDATE);
    }

    private Statement parseSingleStatement(String statement, int position) {
        try {
            Statements statements = CCJSqlParserUtil.parseStatements(statement);
            if (statements.size() != 1) {
                throw reject(position, "The statement must be a single statement");
            }
            return statements.get(0);
        } catch (ValidationException e) {
            throw e;
        } catch (Exception | StackOverflowError e) {
            log.debug("SQL editor statement {} rejected by the parser: {}", position, e.getMessage());
            throw reject(position, "The statement is not valid or cannot be analyzed");
        }
    }

    private void checkNoForbiddenFunction(Statement parsed, int position) {
        try {
            ForbiddenFunctionFinder finder = new ForbiddenFunctionFinder();
            finder.getTables(parsed);
            if (finder.found) {
                throw reject(position, "The statement uses a function that is not allowed");
            }
        } catch (ValidationException e) {
            throw e;
        } catch (RuntimeException e) {
            log.debug("SQL editor statement {} rejected while analyzing its syntax tree", position, e);
            throw reject(position, "The statement uses unsupported syntax");
        }
    }

    private static boolean hasReturning(Statement statement) {
        if (statement instanceof Insert insert) {
            return insert.getReturningClause() != null;
        }
        if (statement instanceof Update update) {
            return update.getReturningClause() != null;
        }
        return statement instanceof Delete delete && delete.getReturningClause() != null;
    }

    private static ValidationException reject(int position, String reason) {
        return new ValidationException("Statement " + position + " rejected: " + reason);
    }

    /** Returns the first keyword in lower case, skipping whitespace and comments; empty if none. */
    static String firstKeyword(String sql) {
        if (sql == null) {
            return "";
        }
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
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
            } else if (Character.isLetter(c) || c == '_') {
                return sql.substring(i, wordEnd(sql, i)).toLowerCase(Locale.ROOT);
            } else {
                return "";
            }
        }
        return "";
    }

    private static boolean startsWith(String sql, int i, char first, char second) {
        return i + 1 < sql.length() && sql.charAt(i) == first && sql.charAt(i + 1) == second;
    }

    private static int wordEnd(String sql, int start) {
        int j = start + 1;
        while (j < sql.length() && (Character.isLetterOrDigit(sql.charAt(j)) || sql.charAt(j) == '_')) {
            j++;
        }
        return j;
    }

    /** Walks the whole syntax tree (subqueries, expressions) looking for forbidden functions. */
    private final class ForbiddenFunctionFinder extends TablesNamesFinder<Void> {
        private boolean found;

        @Override
        public <S> Void visit(Function function, S context) {
            List<String> parts = function.getMultipartName();
            String name = parts == null || parts.isEmpty() ? function.getName() : parts.get(parts.size() - 1);
            if (name != null && dialect.isForbiddenFunction(name.replace("\"", ""))) {
                found = true;
            }
            return super.visit(function, context);
        }
    }
}
