package org.myorganization.template.domain.criteria;

import java.time.OffsetDateTime;

import org.myorganization.template.domain.enums.InterfaceLogStatus;
import org.myorganization.template.domain.enums.InterfaceOperationType;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for InterfaceLog listings.
 *
 * @param fromDate      filter start instant in UTC (inclusive)
 * @param toDate        filter end instant in UTC (exclusive)
 * @param operationType filter by interface operation type
 * @param interfaceName filter by interface name
 * @param status        filter by log status
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class InterfaceLogCriteria extends AbstractCriteria {

    private final OffsetDateTime fromDate;

    private final OffsetDateTime toDate;

    private final InterfaceOperationType operationType;

    private final String interfaceName;

    private final InterfaceLogStatus status;
}
