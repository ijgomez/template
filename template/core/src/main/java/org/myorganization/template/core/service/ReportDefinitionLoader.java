package org.myorganization.template.core.service;

import java.util.Optional;

import org.myorganization.template.core.config.CacheConfig;
import org.myorganization.template.core.repository.ReportDefinitionRepository;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Loads the parsed and validated definition of a report. The result is cached (see
 * {@link CacheConfig#REPORT_DEFINITION_DOCUMENTS}) so executing a report does not read and
 * parse the stored JSON on every call; {@link ReportDefinitionService#save} evicts the entry.
 *
 * <p>It is a separate bean (not a method of {@code ReportService}) so the cache proxy applies.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReportDefinitionLoader {

    private final ReportDefinitionRepository reportDefinitionRepository;
    private final ReportDefinitionValidator definitionValidator;

    /**
     * Reads and parses the stored definition of a report.
     *
     * @param reportId the report identifier
     * @return the definition document, or empty if the report has none (an empty result is not cached)
     * @throws IllegalStateException if the stored definition is not valid (never cached)
     */
    @Cacheable(cacheNames = CacheConfig.REPORT_DEFINITION_DOCUMENTS, key = "#reportId",
            unless = "#result == null")
    public Optional<ReportDefinitionDocument> load(Long reportId) {
        return reportDefinitionRepository.findByReportId(reportId).map(entity -> {
            ReportDefinitionValidation validation = definitionValidator.validate(entity.getDefinition());
            if (!validation.isValid()) {
                log.error("Stored definition of report {} is not valid: {}", reportId, validation.errors());
                throw new IllegalStateException("The report definition is not valid");
            }
            return validation.document();
        });
    }
}
