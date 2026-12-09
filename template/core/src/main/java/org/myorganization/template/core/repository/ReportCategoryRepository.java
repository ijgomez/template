package org.myorganization.template.core.repository;

import java.util.Optional;

import org.myorganization.template.domain.entity.ReportCategory;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for ReportCategory entity.
 */
public interface ReportCategoryRepository extends JpaRepository<ReportCategory, Long> {

    /**
     * Finds a category by its exact name.
     *
     * @param name category name
     * @return the category, if it exists
     */
    Optional<ReportCategory> findByName(String name);
}
