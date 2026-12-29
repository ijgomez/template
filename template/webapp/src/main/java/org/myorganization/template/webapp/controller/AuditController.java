package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.dto.AuditLogDTO;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * REST controller for audit log consultation (read-only).
 * <p>
 * Exposes GET endpoints for querying system audit records under the
 * administration module. No create, update or delete operations are
 * available — audit logs are immutable.
 */
@RequestMapping("/api/v1/administration/audit")
public interface AuditController {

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
    ResponseEntity<Page<AuditLogDTO>> findBy(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime toDate,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) OperationType operationType,
            @RequestParam(required = false) AuditSection section,
            Pageable pageable);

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
    ResponseEntity<Long> countBy(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime toDate,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) OperationType operationType,
            @RequestParam(required = false) AuditSection section);

    /**
     * Exports the records matching the filters as a CSV file (UTF-8 with BOM), with the headers in
     * the language of the user and dates in the user's time zone. Pagination is ignored; only the
     * sort is applied. The same filters and permissions as the list apply.
     *
     * @param fromDate      optional start instant, ISO-8601 with offset (inclusive)
     * @param toDate        optional end instant, ISO-8601 with offset (exclusive)
     * @param username      optional filter by username (partial match)
     * @param operationType optional filter by operation type
     * @param section       optional filter by audit section
     * @param pageable sort information (page and size are ignored)
     * @param ctx      export settings resolved from the {@code lang} and {@code timeZone} request parameters
     * @return 200 OK with the CSV file
     */
    @GetMapping("/export")
    ResponseEntity<byte[]> export(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime toDate,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) OperationType operationType,
            @RequestParam(required = false) AuditSection section,
            Pageable pageable,
            CsvContext ctx);
}
