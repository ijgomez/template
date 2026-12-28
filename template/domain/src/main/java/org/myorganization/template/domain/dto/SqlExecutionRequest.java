package org.myorganization.template.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request to execute a SQL script.
 *
 * @param sql script text, up to 100000 characters
 */
public record SqlExecutionRequest(
        @NotBlank @Size(max = 100000) String sql
) {
}
