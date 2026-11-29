package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.criteria.AuditCriteria;
import org.myorganization.template.domain.dto.AuditLogDTO;
import org.myorganization.template.domain.entity.AuditLog_;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller for audit log consultation (read-only).
 * <p>
 * Exposes GET endpoints for querying system audit records under the
 * administration module. No create, update or delete operations are
 * available — audit logs are immutable.
 */
@RestController
@RequestMapping("/api/v1/administration/audit")
@RequiredArgsConstructor
public class AuditController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            AuditLog_.ID, AuditLog_.TIMESTAMP, AuditLog_.USERNAME, AuditLog_.OPERATION_TYPE,
            AuditLog_.SECTION, AuditLog_.ENTITY_ID, AuditLog_.ENTITY_NAME);

    private final AuditService auditService;

    /**
     * Lists audit log entries with pagination and optional filters.
     *
     * @param fromDate      optional start instant, ISO-8601 with offset (inclusive)
     * @param toDate        optional end instant, ISO-8601 with offset (exclusive)
     * @param username      optional filter by username (partial match)
     * @param operationType optional filter by operation type
     * @param section       optional filter by audit section
     * @param pageable      pagination information (page, size, sort)
     * @return 200 OK with paginated list of audit log entries
     */
    @GetMapping
    public ResponseEntity<Page<AuditLogDTO>> findAll(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime toDate,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) OperationType operationType,
            @RequestParam(required = false) AuditSection section,
            Pageable pageable) {

        AuditCriteria criteria = new AuditCriteria(fromDate, toDate, username, operationType, section);
        Page<AuditLogDTO> page = auditService.findByCriteria(criteria,
                SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return ResponseEntity.ok(page);
    }

    /**
     * Counts audit log entries matching the given filters.
     *
     * @param fromDate      optional start instant, ISO-8601 with offset (inclusive)
     * @param toDate        optional end instant, ISO-8601 with offset (exclusive)
     * @param username      optional filter by username (partial match)
     * @param operationType optional filter by operation type
     * @param section       optional filter by audit section
     * @return 200 OK with the total count
     */
    @GetMapping("/count")
    public ResponseEntity<Long> count(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime toDate,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) OperationType operationType,
            @RequestParam(required = false) AuditSection section) {

        AuditCriteria criteria = new AuditCriteria(fromDate, toDate, username, operationType, section);
        long total = auditService.countByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

}
