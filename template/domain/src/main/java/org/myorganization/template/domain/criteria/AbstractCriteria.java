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
}
