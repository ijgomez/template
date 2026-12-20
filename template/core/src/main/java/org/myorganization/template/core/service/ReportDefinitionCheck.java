package org.myorganization.template.core.service;

import java.util.List;

import org.myorganization.template.domain.dto.ReportDefinitionDocument;

/**
 * Extension point of {@link ReportDefinitionValidator}: an additional validation applied to a
 * definition that already passed the JSON Schema and the structural checks (for example, that
 * the datasource exists or that the SQL is a single read-only {@code SELECT}).
 */
@FunctionalInterface
public interface ReportDefinitionCheck {

    /**
     * Checks the definition.
     *
     * @param document the structurally valid definition
     * @return the error messages; empty if the definition is valid
     */
    List<String> check(ReportDefinitionDocument document);
}
