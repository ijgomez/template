package org.myorganization.template.core.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.myorganization.template.core.helper.SqlNamedParameterExtractor;
import org.myorganization.template.domain.dto.ColumnDef;
import org.myorganization.template.domain.dto.FilterDef;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.enums.ReportQueryLanguage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;

import lombok.extern.slf4j.Slf4j;

/**
 * Validates report definition documents: JSON Schema, structural coherence (filters versus
 * query parameters, unique columns, valid names, {@code HQL} rejected) and any registered
 * {@link ReportDefinitionCheck} (datasource existence, SQL validation).
 *
 * <p>Error messages never include the query text.
 */
@Slf4j
@Component
public class ReportDefinitionValidator {

    private static final String SCHEMA_RESOURCE = "/report-definition/report-definition.schema.json";
    private static final Pattern FILTER_NAME = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
    private static final Pattern COLUMN_FIELD = Pattern.compile("^[a-z_][a-z0-9_]*$");

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION.mappedFeature());
    private final JsonSchema schema = loadSchema();
    private final List<ReportDefinitionCheck> checks;

    /**
     * Spring constructor.
     *
     * @param checks additional checks registered in the context (may be none)
     */
    @Autowired
    public ReportDefinitionValidator(ObjectProvider<ReportDefinitionCheck> checks) {
        this(checks.orderedStream().toList());
    }

    /**
     * Creates a validator with explicit additional checks.
     *
     * @param checks additional checks applied after the structural ones
     */
    public ReportDefinitionValidator(List<ReportDefinitionCheck> checks) {
        this.checks = List.copyOf(checks);
    }

    /**
     * Validates the JSON text of a definition and parses it.
     *
     * @param json the definition JSON
     * @return the errors and, if valid, the parsed document
     */
    public ReportDefinitionValidation validate(String json) {
        if (json == null || json.isBlank()) {
            return invalid("The definition is empty");
        }
        JsonNode tree;
        try {
            tree = mapper.readTree(json);
        } catch (IOException e) {
            log.debug("Report definition is not valid JSON", e);
            return invalid("The definition is not valid JSON");
        }
        Set<ValidationMessage> schemaErrors = schema.validate(tree);
        if (!schemaErrors.isEmpty()) {
            return new ReportDefinitionValidation(
                    schemaErrors.stream().map(ValidationMessage::getMessage).sorted().toList(), null);
        }
        ReportDefinitionDocument document;
        try {
            document = mapper.treeToValue(tree, ReportDefinitionDocument.class);
        } catch (IOException e) {
            log.debug("Report definition cannot be mapped", e);
            return invalid("The definition cannot be read");
        }
        return validate(document);
    }

    /**
     * Validates an already parsed definition (structural checks and extension checks).
     *
     * @param document the definition
     * @return the errors and, if valid, the same document
     */
    public ReportDefinitionValidation validate(ReportDefinitionDocument document) {
        List<String> errors = new ArrayList<>(checkStructure(document));
        if (errors.isEmpty()) {
            checks.forEach(check -> errors.addAll(check.check(document)));
        }
        return new ReportDefinitionValidation(errors, errors.isEmpty() ? document : null);
    }

    private List<String> checkStructure(ReportDefinitionDocument document) {
        List<String> errors = new ArrayList<>();
        if (document == null || document.query() == null) {
            errors.add("query is required");
            return errors;
        }
        if (document.query().language() == ReportQueryLanguage.HQL) {
            errors.add("query.language HQL is not supported yet");
        }
        errors.addAll(checkFilters(document));
        errors.addAll(checkColumns(document.columns()));
        return errors;
    }

    private List<String> checkFilters(ReportDefinitionDocument document) {
        List<String> errors = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (FilterDef filter : nullSafe(document.filters())) {
            if (filter.name() == null || !FILTER_NAME.matcher(filter.name()).matches()) {
                errors.add("Invalid filter name: " + filter.name());
            } else if (!names.add(filter.name())) {
                errors.add("Duplicate filter name: " + filter.name());
            }
        }
        Set<String> params = SqlNamedParameterExtractor.extract(document.query().text());
        Set<String> undeclared = new TreeSet<>(params);
        undeclared.removeAll(names);
        Set<String> unused = new TreeSet<>(names);
        unused.removeAll(params);
        if (!undeclared.isEmpty()) {
            errors.add("Query parameters without a declared filter: " + String.join(", ", undeclared));
        }
        if (!unused.isEmpty()) {
            errors.add("Filters not used in the query: " + String.join(", ", unused));
        }
        return errors;
    }

    private List<String> checkColumns(List<ColumnDef> columns) {
        List<String> errors = new ArrayList<>();
        Set<String> fields = new HashSet<>();
        for (ColumnDef column : nullSafe(columns)) {
            if (column.field() == null || !COLUMN_FIELD.matcher(column.field()).matches()) {
                errors.add("Invalid column field: " + column.field());
            } else if (!fields.add(column.field())) {
                errors.add("Duplicate column field: " + column.field());
            }
        }
        return errors;
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static ReportDefinitionValidation invalid(String message) {
        return new ReportDefinitionValidation(List.of(message), null);
    }

    private static JsonSchema loadSchema() {
        try (InputStream in = ReportDefinitionValidator.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing resource " + SCHEMA_RESOURCE);
            }
            return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(in);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + SCHEMA_RESOURCE, e);
        }
    }
}
