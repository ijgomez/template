package org.myorganization.template.webapp.controller;

import org.myorganization.template.core.service.ReportDefinitionService;
import org.myorganization.template.domain.dto.ReportDefinitionSaveResult;
import org.myorganization.template.domain.dto.ReportDefinitionTestResult;
import org.myorganization.template.webapp.dto.ReportDefinitionTestRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import org.myorganization.template.domain.dto.ReportDefinitionDTO;

/**
 * REST controller implementation of {@link ReportDefinitionController}.
 * <p>
 * Pure delegation to {@link ReportDefinitionService}; authorization is handled in {@code SecurityConfig}.
 */
@RestController
@RequiredArgsConstructor
public class ReportDefinitionControllerImpl implements ReportDefinitionController {

    private final ReportDefinitionService reportDefinitionService;

    @Override
    public ResponseEntity<ReportDefinitionDTO> findByReportId(Long id) {
        return reportDefinitionService.findByReportId(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Override
    public ResponseEntity<Object> save(Long id, String json) {
        ReportDefinitionSaveResult result = reportDefinitionService.save(id, json);
        if (!result.saved()) {
            return ResponseEntity.badRequest().body(result);
        }
        return ResponseEntity.ok(result.definition());
    }

    @Override
    public ResponseEntity<Object> test(Long id, ReportDefinitionTestRequest request) {
        String json = request.definition() == null ? null : request.definition().toString();
        ReportDefinitionTestResult result =
                reportDefinitionService.test(id, json, request.filterValues());
        if (!result.errors().isEmpty()) {
            return ResponseEntity.badRequest().body(result);
        }
        return ResponseEntity.ok(result.result());
    }
}
