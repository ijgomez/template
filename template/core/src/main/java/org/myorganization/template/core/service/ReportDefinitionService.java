package org.myorganization.template.core.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.myorganization.template.core.audit.AuditDetailContext;
import org.myorganization.template.core.audit.Auditable;
import org.myorganization.template.core.config.CacheConfig;
import org.myorganization.template.core.repository.ReportDefinitionRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.domain.dto.ReportDefinitionDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.dto.ReportDefinitionSaveResult;
import org.myorganization.template.domain.dto.ReportDefinitionTestResult;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.domain.entity.ReportDefinition;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Manages the declarative definition (filters, query, columns) of a report: reads it, validates
 * and saves it (upsert, 1:1 with the report) and runs it with a low row limit without saving.
 *
 * <p>Validation errors are returned as a list of messages; they never contain the query text or
 * driver messages. Both {@link #save} and {@link #test} are audited; the audit detail includes
 * the SHA-256 hash of the definition, never the definition itself.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReportDefinitionService {

    private static final String ENTITY_NAME = "Report";
    private static final String REPORT_DEFINITION_ENTITY = "ReportDefinition";
    static final int TEST_MAX_ROWS = 10;

    private final ReportRepository reportRepository;
    private final ReportDefinitionRepository reportDefinitionRepository;
    private final ReportDefinitionValidator validator;
    private final ReportParameterConverter parameterConverter;
    private final ReportQueryExecutor queryExecutor;

    /**
     * Finds the definition of a report. The result is cached (see
     * {@link CacheConfig#REPORT_DEFINITIONS}); {@link #save} evicts the entry.
     *
     * @param reportId the report identifier
     * @return the definition, or empty if the report has none (an empty result is not cached)
     * @throws EntityNotFoundException if the report does not exist
     */
    @Cacheable(cacheNames = CacheConfig.REPORT_DEFINITIONS, key = "#reportId", unless = "#result == null")
    public Optional<ReportDefinitionDTO> findByReportId(Long reportId) {
        requireReport(reportId);
        return reportDefinitionRepository.findByReportId(reportId).map(this::toDTO);
    }

    /**
     * Validates and saves (creates or replaces) the definition of a report.
     *
     * @param reportId the report identifier
     * @param json     the definition JSON text
     * @return the errors, or the saved definition if it is valid
     * @throws EntityNotFoundException if the report does not exist
     */
    @Auditable(operationType = OperationType.UPDATE, section = AuditSection.REPORTS,
            entityName = REPORT_DEFINITION_ENTITY)
    @CacheEvict(cacheNames = { CacheConfig.REPORT_DEFINITIONS, CacheConfig.REPORT_DEFINITION_DOCUMENTS },
            key = "#reportId")
    @Transactional
    public ReportDefinitionSaveResult save(Long reportId, String json) {
        Report report = requireReport(reportId);
        String hash = sha256(json);
        ReportDefinitionValidation validation = validator.validate(json);
        if (!validation.isValid()) {
            AuditDetailContext.set("Definition rejected (hash=" + hash + ", errors="
                    + validation.errors().size() + ")");
            return new ReportDefinitionSaveResult(validation.errors(), null);
        }
        Optional<ReportDefinition> existing = reportDefinitionRepository.findByReportId(reportId);
        ReportDefinition entity = existing.orElseGet(ReportDefinition::new);
        entity.setReport(report);
        entity.setSchemaVersion(validation.document().schemaVersion());
        entity.setDefinition(json);
        ReportDefinition saved = reportDefinitionRepository.save(entity);
        AuditDetailContext.set("Definition " + (existing.isPresent() ? "updated" : "created")
                + " (schemaVersion=" + saved.getSchemaVersion() + ", sha256=" + hash + ")");
        return new ReportDefinitionSaveResult(List.of(), toDTO(saved));
    }

    /**
     * Validates a definition and runs it with at most {@value #TEST_MAX_ROWS} rows, without
     * saving it.
     *
     * @param reportId     the report identifier
     * @param json         the definition JSON text
     * @param filterValues the filter values (by filter name); may be {@code null}
     * @return the errors, or the limited result if it ran
     * @throws EntityNotFoundException if the report does not exist
     */
    @Auditable(operationType = OperationType.EXECUTE, section = AuditSection.REPORTS,
            entityName = REPORT_DEFINITION_ENTITY)
    public ReportDefinitionTestResult test(Long reportId, String json, Map<String, Object> filterValues) {
        requireReport(reportId);
        String hash = sha256(json);
        ReportDefinitionValidation validation = validator.validate(json);
        if (!validation.isValid()) {
            return rejected(hash, validation.errors());
        }
        ReportDefinitionDocument document = validation.document();
        try {
            Map<String, Object> params = parameterConverter.convert(document.filters(),
                    filterValues == null ? Map.of() : filterValues);
            ReportResultDTO result = queryExecutor.execute(document, params, PageRequest.of(0, TEST_MAX_ROWS));
            AuditDetailContext.set("Definition tested (sha256=" + hash + ", rows="
                    + result.rows().size() + ")");
            return new ReportDefinitionTestResult(List.of(), result);
        } catch (ValidationException e) {
            return rejected(hash, List.of(e.getMessage()));
        } catch (DataAccessException e) {
            log.warn("Test execution of the definition of report {} failed", reportId, e);
            return rejected(hash, List.of("The query could not be executed"));
        }
    }

    private static ReportDefinitionTestResult rejected(String hash, List<String> errors) {
        AuditDetailContext.set("Definition test rejected (sha256=" + hash + ", errors=" + errors.size() + ")");
        return new ReportDefinitionTestResult(errors, null);
    }

    private Report requireReport(Long reportId) {
        return reportRepository.findById(reportId)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, reportId));
    }

    private ReportDefinitionDTO toDTO(ReportDefinition entity) {
        return new ReportDefinitionDTO(entity.getReport().getId(), entity.getSchemaVersion(),
                entity.getDefinition(), entity.getCreatedAt(), entity.getLastModifiedAt());
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
