package org.myorganization.template.domain.criteria;

import org.springframework.data.domain.Pageable;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Base class for all search criteria. Carries the pagination and sorting
 * information shared by every paginated listing.
 * <p>
 * When {@code pageable} is {@code null}, services treat the query as unpaged.
 */
@Getter
@Setter
@ToString
@EqualsAndHashCode
public abstract class AbstractCriteria {

    /**
     * Pagination and sorting information for the query.
     */
    private Pageable pageable;

    /**
     * Username of the authenticated user that issues the query, set by the web layer when the
     * criteria is built. It is not a filter by itself; it is available to any query that needs
     * to know who is asking (for example, to restrict data by ownership).
     */
    private String loggedUsername;
}
