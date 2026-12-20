package org.myorganization.template.domain.dto;

import java.util.List;

/**
 * Outcome of saving a report definition.
 *
 * @param errors     validation errors (empty if saved); never include query text or driver messages
 * @param definition the saved definition, {@code null} if there were errors
 */
public record ReportDefinitionSaveResult(List<String> errors, ReportDefinitionDTO definition) {

    public ReportDefinitionSaveResult {
        errors = List.copyOf(errors);
    }

    /**
     * @return whether the definition was saved
     */
    public boolean saved() {
        return errors.isEmpty();
    }
}
