package org.myorganization.template.webapp.controller;

import java.util.List;
import java.util.Map;

import org.myorganization.template.domain.dto.ReportDTO;
import org.myorganization.template.domain.dto.ReportFilterDTO;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.enums.ExportFormat;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * REST controller for report operations.
 * <p>
 * Exposes endpoints for listing user-assigned reports, retrieving filter definitions,
 * executing reports with pagination, and exporting reports in multiple formats.
 * All operations are scoped to the authenticated user.
 */
@RequestMapping("/api/v1/reports")
public interface ReportController {

    /**
     * Lists reports assigned to the authenticated user.
     *
     * @return 200 OK with the list of reports assigned to the user
     */
    @GetMapping
    ResponseEntity<List<ReportDTO>> findByUser();

    /**
     * Lists all available reports in the system.
     * Used by the admin UI to assign reports to users.
     *
     * @return 200 OK with the list of all reports
     */
    @GetMapping("/all")
    ResponseEntity<List<ReportDTO>> findAll();

    /**
     * Lists all reports with server-side pagination and optional name filter.
     * Used by selection modals that need paginated results.
     *
     * @param name     optional partial name filter
     * @param pageable pagination parameters (page, size, sort)
     * @return 200 OK with paginated report results
     */
    @GetMapping("/search")
    ResponseEntity<Page<ReportDTO>> search(
            @RequestParam(required = false) String name,
            Pageable pageable);

    /**
     * Retrieves filter definitions for a given report.
     * <p>
     * The report must be assigned to the authenticated user (SEC-08).
     *
     * @param id the report identifier
     * @return 200 OK with the list of filter definitions
     */
    @GetMapping("/{id}/filters")
    ResponseEntity<List<ReportFilterDTO>> getFilters(@PathVariable Long id);

    /**
     * Executes a report with the given filters and returns paginated results.
     * <p>
     * The page is zero-based. {@code size} is silently capped by Spring Data
     * ({@code max-page-size}) and the effective value is returned in the body.
     * {@code sort=field,dir} is validated against the report definition whitelist.
     * Reports without definition return the placeholder rows, flagged with
     * {@code withoutDefinition=true} in the body.
     *
     * @param id       the report identifier
     * @param filters  the filter values as key-value pairs
     * @param pageable pagination parameters (page, size, sort)
     * @return 200 OK with the column metadata, rows and page information
     */
    @PostMapping("/{id}/execute")
    ResponseEntity<ReportResultDTO> execute(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> filters,
            Pageable pageable);

    /**
     * Exports a report in the specified format.
     * <p>
     * Returns the file as a byte array with appropriate Content-Type and
     * Content-Disposition headers for download.
     *
     * @param id      the report identifier
     * @param format  the export format (PDF, XLSX, CSV, TXT)
     * @param filters the filter values as key-value pairs
     * @return 200 OK with the exported file content
     */
    @PostMapping("/{id}/export/{format}")
    ResponseEntity<byte[]> export(
            @PathVariable Long id,
            @PathVariable ExportFormat format,
            @RequestBody(required = false) Map<String, Object> filters);

}
