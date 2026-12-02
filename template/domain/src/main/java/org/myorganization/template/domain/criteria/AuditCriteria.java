package org.myorganization.template.domain.criteria;

import java.time.OffsetDateTime;

import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for AuditLog listings.
 *
 * @param fromDate      filter start instant in UTC (inclusive)
 * @param toDate        filter end instant in UTC (exclusive)
 * @param username      filter by username
 * @param operationType filter by operation type
 * @param section       filter by audit section
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class AuditCriteria extends AbstractCriteria {

    private final OffsetDateTime fromDate;

    private final OffsetDateTime toDate;

    private final String username;

    private final OperationType operationType;

    private final AuditSection section;
}
