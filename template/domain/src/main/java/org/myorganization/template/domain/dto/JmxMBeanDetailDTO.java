package org.myorganization.template.domain.dto;

import java.util.List;

/**
 * Detail of an MBean: metadata, attributes and operations.
 *
 * @param objectName  canonical object name
 * @param className   MBean implementation class name
 * @param description MBean description
 * @param attributes  attributes with their values
 * @param operations  operations exposed
 */
public record JmxMBeanDetailDTO(
        String objectName,
        String className,
        String description,
        List<JmxAttributeDTO> attributes,
        List<JmxOperationDTO> operations
) {
}
