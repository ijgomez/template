package org.myorganization.template.domain.dto;

import java.util.List;

/**
 * Operation exposed by an MBean (read-only listing, never invoked).
 *
 * @param name        operation name
 * @param returnType  return type name
 * @param description operation description
 * @param parameters  operation parameters
 */
public record JmxOperationDTO(
        String name,
        String returnType,
        String description,
        List<JmxParameterDTO> parameters
) {
}
