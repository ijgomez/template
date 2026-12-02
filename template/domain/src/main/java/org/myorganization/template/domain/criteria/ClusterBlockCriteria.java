package org.myorganization.template.domain.criteria;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for ClusterBlock listings.
 *
 * @param name filter by block name (partial match)
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class ClusterBlockCriteria extends AbstractCriteria {

    private final String name;
}
