package org.myorganization.template.webapp.controller;

import org.myorganization.template.domain.dto.ReportDefinitionDTO;
import org.myorganization.template.domain.dto.ReportDefinitionSaveResult;
import org.myorganization.template.domain.dto.ReportDefinitionTestResult;
import org.myorganization.template.webapp.dto.ReportDefinitionTestRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * REST controller for the declarative definition of a report.
 * <p>
 * All operations require the {@code REPORT_DEFINITION_WRITE} authority (see {@code SecurityConfig}).
 */
@RequestMapping("/api/v1/reports/{id}/definition")
public interface ReportDefinitionController {

    /**
     * Reads the definition of a report.
     *
     * @param id the report identifier
     * @return 200 OK with the definition; 204 No Content if the report has no definition yet;
     *         404 Not Found if the report does not exist
     */
    @GetMapping
    ResponseEntity<ReportDefinitionDTO> findByReportId(@PathVariable Long id);

    /**
     * Validates and saves (creates or replaces) the definition of a report.
     *
     * @param id   the report identifier
     * @param json the definition document as JSON text
     * @return 200 OK with the saved definition; 400 Bad Request with the list of errors in the
     *         body ({@code errors}) if the definition is invalid; 404 if the report does not exist
     */
    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> save(@PathVariable Long id, @RequestBody String json);

    /**
     * Validates a definition and runs it with a low row limit, without saving it.
     *
     * @param id      the report identifier
     * @param request the definition and the filter values
     * @return 200 OK with the limited result; 400 Bad Request with the list of errors in the body
     *         ({@code errors}); 404 if the report does not exist
     */
    @PostMapping(path = "/test", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> test(@PathVariable Long id, @RequestBody ReportDefinitionTestRequest request);
}
