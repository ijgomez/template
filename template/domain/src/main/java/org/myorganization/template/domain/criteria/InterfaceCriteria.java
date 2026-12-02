package org.myorganization.template.domain.criteria;

import org.myorganization.template.domain.enums.InterfaceStatus;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for Interface (configuration) listings.
 *
 * @param name     partial, case-insensitive match on the interface name
 * @param protocol partial, case-insensitive match on the protocol
 * @param status   exact match on the interface status
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class InterfaceCriteria extends AbstractCriteria {

    private final String name;

    private final String protocol;

    private final InterfaceStatus status;
}
