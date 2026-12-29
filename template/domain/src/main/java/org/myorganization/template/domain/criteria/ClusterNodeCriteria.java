package org.myorganization.template.domain.criteria;

import org.myorganization.template.domain.enums.NodeStatus;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for cluster node listings.
 *
 * @param hostname filter by hostname (partial match, case-insensitive)
 * @param status   filter by node status
 * @param master   filter by master flag; {@code null} means no filter
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class ClusterNodeCriteria extends AbstractCriteria {

    private final String hostname;
    private final NodeStatus status;
    private final Boolean master;
}
