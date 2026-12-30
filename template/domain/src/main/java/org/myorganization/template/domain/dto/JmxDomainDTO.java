package org.myorganization.template.domain.dto;

/**
 * JMX domain with the number of MBeans registered in it.
 *
 * @param name       domain name
 * @param mbeanCount number of MBeans in the domain
 */
public record JmxDomainDTO(
        String name,
        int mbeanCount
) {
}
