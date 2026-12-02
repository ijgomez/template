package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.criteria.AuditCriteria;
import org.myorganization.template.domain.dto.AuditLogDTO;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AuditControllerImpl}.
 */
class AuditControllerTest {

    private AuditService auditService;
    private AuditControllerImpl auditController;

    @BeforeEach
    void setUp() {
        auditService = mock(AuditService.class);
        auditController = new AuditControllerImpl(auditService);
    }

    @Test
    void findBy_shouldReturnPageOfAuditLogs() {
        // given
        Pageable pageable = PageRequest.of(0, 10);
        Page<AuditLogDTO> page = new PageImpl<>(List.of(sampleLog(1L)), pageable, 1);
        when(auditService.findByCriteria(argThat((AuditCriteria c) -> pageable.equals(c.getPageable())))).thenReturn(page);

        // when
        ResponseEntity<Page<AuditLogDTO>> response =
                auditController.findBy(null, null, null, null, null, pageable);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).hasSize(1);
        assertThat(response.getBody().getContent().getFirst().username()).isEqualTo("admin");
    }

    @Test
    void findBy_withFilters_shouldPassCriteriaToService() {
        // given
        Pageable pageable = PageRequest.of(0, 10);
        OffsetDateTime from = OffsetDateTime.now(ZoneOffset.UTC).minusDays(1);
        OffsetDateTime to = OffsetDateTime.now(ZoneOffset.UTC);
        Page<AuditLogDTO> page = new PageImpl<>(List.of(), pageable, 0);
        when(auditService.findByCriteria(argThat((AuditCriteria c) -> pageable.equals(c.getPageable())))).thenReturn(page);

        // when
        ResponseEntity<Page<AuditLogDTO>> response = auditController.findBy(
                from, to, "admin", OperationType.CREATE, AuditSection.SECURITY, pageable);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        AuditCriteria expected = new AuditCriteria(from, to, "admin", OperationType.CREATE, AuditSection.SECURITY);
        expected.setPageable(pageable);
        verify(auditService).findByCriteria(eq(expected));
    }

    @Test
    void countBy_shouldReturnTotalCount() {
        // given
        when(auditService.countByCriteria(any(AuditCriteria.class))).thenReturn(7L);

        // when
        ResponseEntity<Long> response = auditController.countBy(null, null, null, null, null);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(7L);
    }

    @Test
    void countBy_withFilters_shouldPassCriteriaToService() {
        // given
        when(auditService.countByCriteria(any(AuditCriteria.class))).thenReturn(2L);

        // when
        ResponseEntity<Long> response = auditController.countBy(
                null, null, "admin", OperationType.DELETE, AuditSection.REPORTS);

        // then
        assertThat(response.getBody()).isEqualTo(2L);
        verify(auditService).countByCriteria(
                eq(new AuditCriteria(null, null, "admin", OperationType.DELETE, AuditSection.REPORTS)));
    }

    private AuditLogDTO sampleLog(Long id) {
        return new AuditLogDTO(id, OffsetDateTime.now(ZoneOffset.UTC), "admin",
                OperationType.CREATE, AuditSection.SECURITY, "1", "user", "detail");
    }

}
