package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.InterfaceMonitorService;
import org.myorganization.template.domain.criteria.InterfaceLogCriteria;
import org.myorganization.template.domain.dto.InterfaceLogDTO;
import org.myorganization.template.domain.enums.InterfaceLogStatus;
import org.myorganization.template.domain.enums.InterfaceOperationType;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link InterfaceMonitorControllerImpl}.
 */
class InterfaceMonitorControllerTest {

    private InterfaceMonitorService interfaceMonitorService;
    private InterfaceMonitorControllerImpl controller;

    @BeforeEach
    void setUp() {
        interfaceMonitorService = mock(InterfaceMonitorService.class);
        controller = new InterfaceMonitorControllerImpl(interfaceMonitorService);
    }

    @Test
    void findLogs_shouldReturnPageOfLogs() {
        Pageable pageable = PageRequest.of(0, 10);
        InterfaceLogDTO logDto = sampleLog(1L);
        Page<InterfaceLogDTO> page = new PageImpl<>(List.of(logDto), pageable, 1);
        when(interfaceMonitorService.findLogsByCriteria(argThat((InterfaceLogCriteria c) -> pageable.equals(c.getPageable())))).thenReturn(page);

        ResponseEntity<Page<InterfaceLogDTO>> response = controller.findBy(0, 10, null, null, null, null, null, null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).hasSize(1);
        assertThat(response.getBody().getContent().getFirst().interfaceName()).isEqualTo("REST API");
    }

    @Test
    void findLogs_withFilters_shouldPassCriteriaToService() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<InterfaceLogDTO> page = new PageImpl<>(List.of(), pageable, 0);
        OffsetDateTime from = OffsetDateTime.now().minusDays(7);
        OffsetDateTime to = OffsetDateTime.now();
        when(interfaceMonitorService.findLogsByCriteria(argThat((InterfaceLogCriteria c) -> pageable.equals(c.getPageable())))).thenReturn(page);

        ResponseEntity<Page<InterfaceLogDTO>> response = controller.findBy(
                0, 10, from, to, InterfaceOperationType.GET, "REST", InterfaceLogStatus.SUCCESS, null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(interfaceMonitorService).findLogsByCriteria(argThat((InterfaceLogCriteria c) -> pageable.equals(c.getPageable())));
    }

    @Test
    void findLogs_withInvalidSort_shouldThrowValidationException() {
        assertThatThrownBy(() -> controller.findBy(0, 10, null, null, null, null, null, "campoInexistente,asc"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("campoInexistente");
        verify(interfaceMonitorService, never()).findLogsByCriteria(any(InterfaceLogCriteria.class));
    }

    @Test
    void countLogs_shouldReturnTotalCount() {
        when(interfaceMonitorService.countLogsByCriteria(any(InterfaceLogCriteria.class))).thenReturn(42L);

        ResponseEntity<Long> response = controller.countBy(null, null, null, null, null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(42L);
    }

    @Test
    void countLogs_withFilters_shouldPassCriteriaToService() {
        OffsetDateTime from = OffsetDateTime.now().minusDays(1);
        when(interfaceMonitorService.countLogsByCriteria(any(InterfaceLogCriteria.class))).thenReturn(5L);

        ResponseEntity<Long> response = controller.countBy(
                from, null, InterfaceOperationType.POST, "SOAP", InterfaceLogStatus.ERROR);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(5L);
        verify(interfaceMonitorService).countLogsByCriteria(any(InterfaceLogCriteria.class));
    }

    @Test
    void findLogById_shouldReturnLogDetail() {
        InterfaceLogDTO logDto = sampleLog(1L);
        when(interfaceMonitorService.findLogById(1L)).thenReturn(logDto);

        ResponseEntity<InterfaceLogDTO> response = controller.findLogById(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(1L);
        assertThat(response.getBody().operationType()).isEqualTo(InterfaceOperationType.GET);
    }

    @Test
    void findLogById_notFound_shouldThrowEntityNotFoundException() {
        when(interfaceMonitorService.findLogById(99L)).thenThrow(new EntityNotFoundException("InterfaceLog", 99L));

        assertThatThrownBy(() -> controller.findLogById(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private InterfaceLogDTO sampleLog(Long id) {
        return new InterfaceLogDTO(id, OffsetDateTime.now(),
                InterfaceOperationType.GET, "REST API",
                "{\"key\":\"value\"}", "{\"result\":\"ok\"}",
                InterfaceLogStatus.SUCCESS);
    }

}
