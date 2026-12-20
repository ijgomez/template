package org.myorganization.template.domain.dto;

import java.time.OffsetDateTime;

/**
 * Data Transfer Object for the stored definition of a report.
 *
 * @param reportId      the report identifier
 * @param schemaVersion version of the document schema
 * @param definition    the definition JSON text
 * @param createdAt     creation timestamp
 * @param lastModifiedAt last modification timestamp
 */
public record ReportDefinitionDTO(
        Long reportId,
        int schemaVersion,
        String definition,
        OffsetDateTime createdAt,
        OffsetDateTime lastModifiedAt
) {
}
