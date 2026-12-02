package org.myorganization.template.domain.criteria;

import org.myorganization.template.domain.enums.ParameterType;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for Parameter listings.
 *
 * @param code        filter by parameter code (partial match)
 * @param description filter by description (partial match)
 * @param type        filter by parameter type
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class ParameterCriteria extends AbstractCriteria {

    private final String code;

    private final String description;

    private final ParameterType type;
}
