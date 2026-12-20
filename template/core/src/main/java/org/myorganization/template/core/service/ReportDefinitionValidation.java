package org.myorganization.template.core.service;

import java.util.List;

import org.myorganization.template.domain.dto.ReportDefinitionDocument;

/**
 * Result of validating a report definition.
 *
 * @param errors   validation error messages (never {@code null}; no query text or driver messages)
 * @param document the parsed definition, only present when there are no errors
 */
public record ReportDefinitionValidation(List<String> errors, ReportDefinitionDocument document) {

    public ReportDefinitionValidation {
        errors = List.copyOf(errors);
    }

    /**
     * @return whether the definition is valid
     */
    public boolean isValid() {
        return errors.isEmpty();
    }
}
