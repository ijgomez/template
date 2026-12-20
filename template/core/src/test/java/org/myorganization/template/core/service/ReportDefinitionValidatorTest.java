package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.helper.SqlNamedParameterExtractor;

class ReportDefinitionValidatorTest {

    private static final String VALID = """
            {
              "schemaVersion": 1,
              "filters": [
                {"name": "from", "label": "l.from", "type": "DATE", "required": true},
                {"name": "status", "label": "l.status", "type": "SELECT", "options": ["ACTIVE", "LOCKED"]}
              ],
              "query": {
                "language": "SQL", "dataSource": "default",
                "text": "SELECT u.login AS login, u.created_at::date AS created_at FROM template.users u WHERE u.created_at >= :from AND (:status IS NULL OR u.status = :status) AND u.note <> ':fake'"
              },
              "columns": [
                {"field": "login", "label": "l.login", "type": "STRING", "sortable": true},
                {"field": "created_at", "label": "l.created", "type": "DATETIME", "width": "180px"}
              ]
            }
            """;

    private final ReportDefinitionValidator validator = new ReportDefinitionValidator(List.of());

    @Test
    @DisplayName("should_acceptDefinition_when_valid")
    void should_acceptDefinition_when_valid() {
        var result = validator.validate(VALID);

        assertThat(result.errors()).isEmpty();
        assertThat(result.document().filters()).hasSize(2);
        assertThat(result.document().filters().get(1).options()).containsExactly("ACTIVE", "LOCKED");
    }

    @Test
    void should_rejectHql_withSpecificMessage() {
        var result = validator.validate(VALID.replace("\"SQL\"", "\"HQL\""));

        assertThat(result.errors()).anyMatch(e -> e.contains("HQL is not supported"));
        assertThat(result.document()).isNull();
    }

    @Test
    void should_rejectCredentialsInQuery() {
        var result = validator.validate(VALID.replace("\"dataSource\": \"default\",",
                "\"dataSource\": \"default\", \"password\": \"x\","));

        assertThat(result.isValid()).isFalse();
    }

    @Test
    void should_rejectUndeclaredParameterAndUnusedFilter() {
        var result = validator.validate(VALID.replace(":from AND", ":other AND"));

        assertThat(result.errors()).anyMatch(e -> e.contains("without a declared filter: other"));
        assertThat(result.errors()).anyMatch(e -> e.contains("not used in the query: from"));
    }

    @Test
    void should_rejectDuplicateColumns() {
        var result = validator.validate(VALID.replace("\"created_at\", \"label\"", "\"login\", \"label\""));

        assertThat(result.errors()).anyMatch(e -> e.contains("Duplicate column field: login"));
    }

    @Test
    void should_rejectInvalidColumnFieldAndFilterName() {
        assertThat(validator.validate(VALID.replace("\"created_at\", \"label\"", "\"t.Created\", \"label\"")).isValid())
                .isFalse();
        assertThat(validator.validate(VALID.replace("\"name\": \"from\"", "\"name\": \"1from\"")).isValid())
                .isFalse();
    }

    @Test
    void should_rejectSelectWithoutOptions_andMalformedJson() {
        assertThat(validator.validate(VALID.replace(", \"options\": [\"ACTIVE\", \"LOCKED\"]", "")).isValid())
                .isFalse();
        assertThat(validator.validate("{not json").errors()).containsExactly("The definition is not valid JSON");
        assertThat(validator.validate("  ").isValid()).isFalse();
    }

    @Test
    void should_notExposeQueryText_inErrors() {
        var result = validator.validate(VALID.replace(":from AND", ":other AND"));

        assertThat(String.join("|", result.errors())).doesNotContain("SELECT");
    }

    @Test
    void should_applyExtensionChecks_afterStructure() {
        var custom = new ReportDefinitionValidator(List.of(doc -> List.of("datasource unknown")));

        assertThat(custom.validate(VALID).errors()).containsExactly("datasource unknown");
    }

    @Test
    void extractor_shouldIgnoreLiteralsCastsAndComments() {
        Set<String> names = SqlNamedParameterExtractor.extract(
                "SELECT a::int, 'x :lit', \"c:q\" FROM t -- :c1\n WHERE /* :c2 */ b = :p1 AND c = :p1 AND d = :p_2 AND e = 'it''s :n'");

        assertThat(names).containsExactly("p1", "p_2");
    }
}
