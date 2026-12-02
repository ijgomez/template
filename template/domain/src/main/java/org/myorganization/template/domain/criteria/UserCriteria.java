package org.myorganization.template.domain.criteria;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Filter criteria for User listings.
 *
 * @param username  filter by username (partial match)
 * @param firstName filter by first name (partial match)
 * @param lastName  filter by last name (partial match)
 * @param email     filter by email (partial match)
 * @param profileId filter by profile identifier
 * @param locked    filter by lock state: {@code true} only locked accounts,
 *                  {@code false} only unlocked accounts, {@code null} no filter
 */
@Getter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
public class UserCriteria extends AbstractCriteria {

    private final String username;

    private final String firstName;

    private final String lastName;

    private final String email;

    private final Long profileId;

    private final Boolean locked;
}
