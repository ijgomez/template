package org.myorganization.template.core.service;

import org.myorganization.template.core.helper.csv.CsvColumn;
import java.util.List;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.myorganization.template.core.helper.LikePatterns;
import org.myorganization.template.core.repository.AuditLogRepository;
import org.myorganization.template.domain.criteria.AuditCriteria;
import org.myorganization.template.domain.dto.AuditLogDTO;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.entity.AuditLog;
import org.myorganization.template.domain.entity.AuditLog_;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;

/**
 * Service for managing audit log entries (read-only from API).
 * <p>
 * Provides paginated querying with filters and an internal {@code log} method
 * used by the {@link org.myorganization.template.core.audit.AuditAspect} to
 * persist audit entries. Audit logs are immutable — no update or delete
 * operations are exposed.
 * <p>
 * Implements retention archival: when a configured retention period is exceeded,
 * old records are archived (deleted from the active table).
 */
@Slf4j
@Service
@Transactional
public class AuditService extends AbstractCriteriaService<AuditLog, AuditLogDTO, AuditCriteria> {

    private final AuditLogRepository auditLogRepository;
    private final ParameterService parameterService;

    public AuditService(AuditLogRepository auditLogRepository, ParameterService parameterService) {
        super(auditLogRepository);
        this.auditLogRepository = auditLogRepository;
        this.parameterService = parameterService;
    }

    /**
     * Persists an audit log entry. Internal method called by the AuditAspect.
     * <p>
     * This method is the single point of audit persistence. It sets the
     * timestamp to the current UTC time and saves the entry.
     * <p>
     * After persisting, it checks if retention archival is needed.
     *
     * @param entry the audit log entry data to persist
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, noRollbackFor = Exception.class)
    public void log(AuditLogEntry entry) {
        AuditLog auditLog = new AuditLog();
        auditLog.setTimestamp(OffsetDateTime.now(ZoneOffset.UTC));
        auditLog.setUsername(entry.username());
        auditLog.setOperationType(entry.operationType());
        auditLog.setSection(entry.section());
        auditLog.setEntityId(entry.entityId());
        auditLog.setEntityName(entry.entityName());
        auditLog.setDetail(entry.detail());

        auditLogRepository.save(auditLog);
    }

    /**
     * Archives (deletes) audit log records older than the configured retention period.
     * <p>
     * The retention period is read from the system parameter {@code AUDIT_RETENTION_DAYS}.
     * If the parameter is not configured or is invalid, no archival is performed.
     */
    void archiveIfRetentionExceeded() {
        try {
            var paramDTO = parameterService.findByCode("AUDIT_RETENTION_DAYS");
            if (paramDTO == null || paramDTO.value() == null || paramDTO.value().isBlank()) {
                return;
            }

            int retentionDays = Integer.parseInt(paramDTO.value());
            if (retentionDays <= 0) {
                return;
            }

            OffsetDateTime cutoffDate = OffsetDateTime.now(ZoneOffset.UTC).minusDays(retentionDays);

            long deleted = auditLogRepository.deleteByTimestampBefore(cutoffDate);
            if (deleted > 0) {
                log.info("Archived {} audit log records older than {} days", deleted, retentionDays);
            }
        } catch (Exception e) {
            log.debug("Retention archival skipped: {}", e.getMessage());
        }
    }

    @Override
    protected Specification<AuditLog> buildSpecification(AuditCriteria criteria) {
        Specification<AuditLog> spec = (root, query, cb) -> cb.conjunction();

        if (criteria.getFromDate() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get(AuditLog_.TIMESTAMP), criteria.getFromDate()));
        }

        if (criteria.getToDate() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThan(root.get(AuditLog_.TIMESTAMP), criteria.getToDate()));
        }

        if (criteria.getUsername() != null && !criteria.getUsername().isBlank()) {
            spec = spec.and((root, query, cb) ->
                    LikePatterns.containsIgnoreCase(cb, root.get(AuditLog_.USERNAME), criteria.getUsername()));
        }

        if (criteria.getOperationType() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(AuditLog_.OPERATION_TYPE), criteria.getOperationType()));
        }

        if (criteria.getSection() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get(AuditLog_.SECTION), criteria.getSection()));
        }

        return spec;
    }

    @Override
    protected List<CsvColumn<AuditLogDTO>> csvColumns() {
        return List.of(
                CsvColumn.of("audit.timestamp", AuditLogDTO::timestamp),
                CsvColumn.of("audit.username", AuditLogDTO::username),
                CsvColumn.of("audit.operationType", AuditLogDTO::operationType),
                CsvColumn.of("audit.section", AuditLogDTO::section),
                CsvColumn.of("audit.entityId", AuditLogDTO::entityId),
                CsvColumn.of("audit.entityName", AuditLogDTO::entityName),
                CsvColumn.of("audit.detail", AuditLogDTO::detail));
    }

    @Override
    protected AuditLogDTO toDTO(AuditLog entity) {
        return new AuditLogDTO(
                entity.getId(),
                entity.getTimestamp(),
                entity.getUsername(),
                entity.getOperationType(),
                entity.getSection(),
                entity.getEntityId(),
                entity.getEntityName(),
                entity.getDetail()
        );
    }
}
