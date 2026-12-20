package org.myorganization.template.webapp.dto;

import java.util.Map;

import tools.jackson.databind.JsonNode;

/**
 * Request body of the report definition test endpoint.
 *
 * @param definition   the definition document (JSON object) to validate and run; not stored
 * @param filterValues the filter values by filter name; may be {@code null}
 */
public record ReportDefinitionTestRequest(JsonNode definition, Map<String, Object> filterValues) {
}
