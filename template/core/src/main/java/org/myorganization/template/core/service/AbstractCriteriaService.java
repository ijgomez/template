package org.myorganization.template.core.service;

import java.util.List;

import org.myorganization.template.core.helper.csv.CsvColumn;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.csv.CsvExporter;
import org.myorganization.template.domain.criteria.AbstractCriteria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generic base service that unifies the criteria-based read operations shared by
 * most CRUD services: paginated search and count using the Specification pattern.
 * <p>
 * Concrete services provide the entity-specific mapping ({@link #toDTO(Object)})
 * and the {@link Specification} builder for their criteria type
 * ({@link #buildSpecification(Object)}). Create, update, delete and any
 * entity-specific read operations remain in the concrete services, since their
 * logic varies too much to be generalized safely.
 *
 * @param <E> the JPA entity type
 * @param <D> the DTO type returned to callers
 * @param <C> the criteria type used for filtering; carries the {@link Pageable}
 */
public abstract class AbstractCriteriaService<E, D, C extends AbstractCriteria> {

    /**
     * Repository providing Specification-based querying for the managed entity.
     */
    protected final JpaSpecificationExecutor<E> specificationExecutor;

    /**
     * @param specificationExecutor the repository supporting Specification queries
     */
    protected AbstractCriteriaService(JpaSpecificationExecutor<E> specificationExecutor) {
        this.specificationExecutor = specificationExecutor;
    }

    /**
     * Maps a managed entity to its DTO representation.
     *
     * @param entity the entity to map
     * @return the corresponding DTO
     */
    protected abstract D toDTO(E entity);

    /**
     * Builds a {@link Specification} from the given criteria.
     *
     * @param criteria the filter criteria
     * @return the specification representing the criteria
     */
    protected abstract Specification<E> buildSpecification(C criteria);

    /**
     * Searches entities matching the given criteria with pagination. The pagination
     * and sorting come from {@link AbstractCriteria#getPageable()}; when absent the
     * query is unpaged.
     *
     * @param criteria the filter criteria, including the pageable
     * @return a page of matching DTOs
     */
    @Transactional(readOnly = true)
    public Page<D> findByCriteria(C criteria) {
        return searchPage(criteria);
    }

    private Page<D> searchPage(C criteria) {
        Pageable pageable = criteria != null && criteria.getPageable() != null
                ? criteria.getPageable()
                : Pageable.unpaged();
        return specificationExecutor.findAll(buildSpecification(criteria), pageable).map(this::toDTO);
    }

    /**
     * Counts entities matching the given criteria.
     *
     * @param criteria the filter criteria
     * @return the total count of matching entities
     */
    @Transactional(readOnly = true)
    public long countByCriteria(C criteria) {
        return countMatching(criteria);
    }

    private long countMatching(C criteria) {
        return specificationExecutor.count(buildSpecification(criteria));
    }

    /**
     * Columns of the CSV export of this entity. Services that support export override it.
     *
     * @return the columns, in order
     * @throws UnsupportedOperationException if the service does not support export
     */
    protected List<CsvColumn<D>> csvColumns() {
        throw new UnsupportedOperationException("CSV export is not supported by " + getClass().getSimpleName());
    }

    /**
     * Exports all entities matching the criteria as a CSV file. Pagination is ignored; only the
     * sorting of {@link AbstractCriteria#getPageable()} is kept.
     *
     * @param criteria the filter criteria
     * @param ctx      export settings (language, time zone, separator, row limit)
     * @return the CSV file content
     * @throws org.myorganization.template.domain.exception.ValidationException if the result exceeds the row limit
     */
    @Transactional(readOnly = true)
    public byte[] exportCsv(C criteria, CsvContext ctx) {
        CsvExporter.checkSize(countMatching(criteria), ctx);
        Sort sort = criteria.getPageable() != null ? criteria.getPageable().getSort() : Sort.unsorted();
        criteria.setPageable(Pageable.unpaged(sort));
        return CsvExporter.write(searchPage(criteria).getContent(), csvColumns(), ctx);
    }
}
