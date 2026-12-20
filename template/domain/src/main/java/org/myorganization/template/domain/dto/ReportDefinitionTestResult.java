package org.myorganization.template.domain.dto;

import java.util.List;

/**
 * Outcome of a test execution of a report definition (nothing is stored).
 *
 * @param errors validation or execution errors (empty if it ran); never include query text or driver messages
 * @param result the limited result, {@code null} if there were errors
 */
public record ReportDefinitionTestResult(List<String> errors, ReportResultDTO result) {

    public ReportDefinitionTestResult {
        errors = List.copyOf(errors);
    }
}
