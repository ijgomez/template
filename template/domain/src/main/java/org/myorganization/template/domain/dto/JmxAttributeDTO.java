package org.myorganization.template.domain.dto;

/**
 * Attribute of an MBean with its converted value.
 *
 * @param name      attribute name
 * @param type      attribute type name
 * @param readable  whether the attribute is readable
 * @param writable  whether the attribute is writable
 * @param value     JSON tree ({@code String}, {@code Number}, {@code Boolean}, {@code null},
 *                  {@code List} or {@code Map}); {@code null} if not readable or on error
 * @param masked    whether the value was replaced by the mask
 * @param truncated whether the value was truncated
 * @param error     simple name of the exception if the read failed, otherwise {@code null}
 */
public record JmxAttributeDTO(
        String name,
        String type,
        boolean readable,
        boolean writable,
        Object value,
        boolean masked,
        boolean truncated,
        String error
) {
}
