package org.myorganization.template.domain.dto;

/**
 * Parameter of a JMX operation.
 *
 * @param name parameter name
 * @param type parameter type name
 */
public record JmxParameterDTO(
        String name,
        String type
) {
}
