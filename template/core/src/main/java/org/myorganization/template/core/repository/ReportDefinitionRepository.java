package org.myorganization.template.core.repository;
import java.util.Optional;
import org.myorganization.template.domain.entity.ReportDefinition;
import org.springframework.data.jpa.repository.JpaRepository;
/**
 * Spring Data JPA repository for ReportDefinition entity.
 */
public interface ReportDefinitionRepository extends JpaRepository<ReportDefinition, Long> {
    /**
     * Finds the definition associated with a report.
     *
     * @param reportId the report identifier
     * @return the definition, if the report has one
     */
    Optional<ReportDefinition> findByReportId(Long reportId);
}
