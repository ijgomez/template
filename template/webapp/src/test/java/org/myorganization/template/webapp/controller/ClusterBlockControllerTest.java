package org.myorganization.template.webapp.controller;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.ClusterNodeService;
import org.myorganization.template.domain.criteria.ClusterBlockCriteria;
import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ClusterBlockControllerImpl}.
 */
class ClusterBlockControllerTest {

    private ClusterNodeService clusterNodeService;
    private ClusterBlockControllerImpl clusterBlockController;

    @BeforeEach
    void setUp() {
        clusterNodeService = mock(ClusterNodeService.class);
        clusterBlockController = new ClusterBlockControllerImpl(clusterNodeService);
    }

    @Test
    void findAllBlocks_shouldReturnPageOfBlocks() {
        Pageable pageable = PageRequest.of(0, 10);
        ClusterBlockDTO block = sampleBlock(1L);
        Page<ClusterBlockDTO> page = new PageImpl<>(List.of(block), pageable, 1);
        when(clusterNodeService.findBlocksByCriteria(argThat((ClusterBlockCriteria c) -> pageable.equals(c.getPageable())))).thenReturn(page);

        ResponseEntity<Page<ClusterBlockDTO>> response = clusterBlockController.findAllBlocks(null, pageable);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getContent()).hasSize(1);
        assertThat(response.getBody().getContent().getFirst().name()).isEqualTo("HEARTBEAT");
    }

    @Test
    void findAllBlocks_withNameFilter_shouldPassCriteriaToService() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<ClusterBlockDTO> page = new PageImpl<>(List.of(), pageable, 0);
        when(clusterNodeService.findBlocksByCriteria(argThat((ClusterBlockCriteria c) -> pageable.equals(c.getPageable())))).thenReturn(page);

        ResponseEntity<Page<ClusterBlockDTO>> response = clusterBlockController.findAllBlocks("HEART", pageable);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(clusterNodeService).findBlocksByCriteria(argThat((ClusterBlockCriteria c) -> pageable.equals(c.getPageable())));
    }

    @Test
    void countBlocks_shouldReturnTotalCount() {
        when(clusterNodeService.countBlocksByCriteria(any(ClusterBlockCriteria.class))).thenReturn(5L);

        ResponseEntity<Long> response = clusterBlockController.countBlocks(null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(5L);
    }

    @Test
    void countBlocks_withNameFilter_shouldPassCriteriaToService() {
        when(clusterNodeService.countBlocksByCriteria(any(ClusterBlockCriteria.class))).thenReturn(2L);

        ResponseEntity<Long> response = clusterBlockController.countBlocks("HEART");

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(2L);
    }

    @Test
    void findBlockById_shouldReturnBlock() {
        ClusterBlockDTO block = sampleBlock(1L);
        when(clusterNodeService.findBlockById(1L)).thenReturn(block);

        ResponseEntity<ClusterBlockDTO> response = clusterBlockController.findBlockById(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(1L);
        assertThat(response.getBody().name()).isEqualTo("HEARTBEAT");
    }

    @Test
    void findBlockById_notFound_shouldThrowEntityNotFoundException() {
        when(clusterNodeService.findBlockById(99L)).thenThrow(new EntityNotFoundException("ClusterBlock", 99L));

        assertThatThrownBy(() -> clusterBlockController.findBlockById(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private ClusterBlockDTO sampleBlock(Long id) {
        return new ClusterBlockDTO(
                id,
                "HEARTBEAT",
                OffsetDateTime.now(ZoneOffset.UTC),
                150L,
                50L,
                300L,
                1000L
        );
    }

}
