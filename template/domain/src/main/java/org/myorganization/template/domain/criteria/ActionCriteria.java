package org.myorganization.template.domain.criteria;

import org.myorganization.template.domain.enums.ActionType;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for Action listings.
 *
 * @param code filter by action code (partial match)
 * @param name filter by action name (partial match)
 * @param type filter by action type
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class ActionCriteria extends AbstractCriteria {

    private final String code;

    private final String name;

    private final ActionType type;
}
