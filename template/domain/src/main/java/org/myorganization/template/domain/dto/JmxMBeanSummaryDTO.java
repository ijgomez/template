package org.myorganization.template.domain.dto;

/**
 * Summary of a registered MBean.
 *
 * @param objectName canonical object name
 * @param domain     domain of the MBean
 */
public record JmxMBeanSummaryDTO(
        String objectName,
        String domain
) {
}
