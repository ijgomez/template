package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.ReportDefinitionService;
import org.myorganization.template.domain.dto.ReportDefinitionDTO;
import org.myorganization.template.domain.dto.ReportDefinitionSaveResult;
import org.myorganization.template.domain.dto.ReportDefinitionTestResult;
import org.myorganization.template.domain.dto.ReportResultDTO;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.webapp.dto.ReportDefinitionTestRequest;
import org.springframework.http.ResponseEntity;

import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ReportDefinitionControllerImpl}: status mapping of GET, PUT and POST /test.
 * Authorization is covered by {@code ReportDefinitionIntegrationTest}.
 */
class ReportDefinitionControllerTest {

    private static final String JSON = "{\"schemaVersion\":1}";

    private ReportDefinitionService service;
    private ReportDefinitionControllerImpl controller;

    @BeforeEach
    void setUp() {
        service = mock(ReportDefinitionService.class);
        controller = new ReportDefinitionControllerImpl(service);
    }

    private static ReportDefinitionDTO dto() {
        return new ReportDefinitionDTO(1L, 1, JSON, OffsetDateTime.now(), OffsetDateTime.now());
    }

    @Test
    @DisplayName("GET: 200 with the definition when it exists")
    void findByReportId_withDefinition_returns200() {
        when(service.findByReportId(1L)).thenReturn(Optional.of(dto()));

        ResponseEntity<ReportDefinitionDTO> response = controller.findByReportId(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().definition()).isEqualTo(JSON);
    }

    @Test
    @DisplayName("GET: 204 when the report has no definition")
    void findByReportId_withoutDefinition_returns204() {
        when(service.findByReportId(1L)).thenReturn(Optional.empty());

        ResponseEntity<ReportDefinitionDTO> response = controller.findByReportId(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(204);
        assertThat(response.getBody()).isNull();
    }

    @Test
    @DisplayName("GET: the 404 of an unknown report propagates for the exception handler")
    void findByReportId_unknownReport_propagatesEntityNotFound() {
        when(service.findByReportId(9L)).thenThrow(new EntityNotFoundException("Report", 9L));

        assertThatThrownBy(() -> controller.findByReportId(9L)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("PUT: 200 with the saved definition")
    void save_validDefinition_returns200() {
        when(service.save(1L, JSON)).thenReturn(new ReportDefinitionSaveResult(List.of(), dto()));

        ResponseEntity<?> response = controller.save(1L, JSON);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isInstanceOf(ReportDefinitionDTO.class);
    }

    @Test
    @DisplayName("PUT: 400 with the list of errors when the definition is invalid")
    void save_invalidDefinition_returns400WithErrors() {
        ReportDefinitionSaveResult result = new ReportDefinitionSaveResult(List.of("bad query"), null);
        when(service.save(1L, JSON)).thenReturn(result);

        ResponseEntity<?> response = controller.save(1L, JSON);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isSameAs(result);
    }

    @Test
    @DisplayName("PUT: the 404 of an unknown report propagates")
    void save_unknownReport_propagatesEntityNotFound() {
        when(service.save(9L, JSON)).thenThrow(new EntityNotFoundException("Report", 9L));

        assertThatThrownBy(() -> controller.save(9L, JSON)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("POST /test: 200 with the limited result")
    void test_validDefinition_returns200() {
        ReportResultDTO result = new ReportResultDTO(List.of(), List.of(), 0, 0, 10, 0);
        Map<String, Object> filters = Map.of("a", "1");
        when(service.test(1L, JSON, filters)).thenReturn(new ReportDefinitionTestResult(List.of(), result));

        ResponseEntity<?> response = controller.test(1L, request(filters));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isSameAs(result);
        verify(service).test(1L, JSON, filters);
    }

    @Test
    @DisplayName("POST /test: 400 with the list of errors")
    void test_invalidDefinition_returns400WithErrors() {
        ReportDefinitionTestResult result = new ReportDefinitionTestResult(List.of("Missing mandatory filters: a"), null);
        when(service.test(1L, JSON, null)).thenReturn(result);

        ResponseEntity<?> response = controller.test(1L, request(null));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isSameAs(result);
    }

    private static ReportDefinitionTestRequest request(Map<String, Object> filters) {
        return new ReportDefinitionTestRequest(JsonMapper.builder().build().readTree(JSON), filters);
    }
}
