package org.myorganization.template.domain.criteria;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for Profile listings.
 *
 * @param name filter by profile name (partial match)
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class ProfileCriteria extends AbstractCriteria {

    private final String name;
}
