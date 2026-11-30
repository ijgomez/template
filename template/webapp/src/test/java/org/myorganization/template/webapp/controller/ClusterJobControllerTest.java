package org.myorganization.template.webapp.controller;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.ClusterJobService;
import org.myorganization.template.domain.dto.ClusterJobDTO;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ClusterJobControllerImpl}.
 */
class ClusterJobControllerTest {

    private ClusterJobService clusterJobService;
    private ClusterJobControllerImpl clusterJobController;

    @BeforeEach
    void setUp() {
        clusterJobService = mock(ClusterJobService.class);
        clusterJobController = new ClusterJobControllerImpl(clusterJobService);
    }

    @Test
    void findJobsByNode_shouldReturnListOfJobs() {
        ClusterJobDTO job = new ClusterJobDTO(1L, 10L, 1, true);
        when(clusterJobService.findJobsByNode(1L)).thenReturn(List.of(job));

        ResponseEntity<List<ClusterJobDTO>> response = clusterJobController.findJobsByNode(1L);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().getFirst().clusterTaskId()).isEqualTo(10L);
        verify(clusterJobService).findJobsByNode(1L);
    }

    @Test
    void assignJob_shouldReturnCreated() {
        ClusterJobDTO request = new ClusterJobDTO(null, 10L, 2, true);
        ClusterJobDTO created = new ClusterJobDTO(1L, 10L, 2, true);
        when(clusterJobService.assignJob(1L, request)).thenReturn(created);

        ResponseEntity<ClusterJobDTO> response = clusterJobController.assignJob(1L, request);

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().clusterNodeId()).isEqualTo(1L);
        assertThat(response.getBody().clusterTaskId()).isEqualTo(10L);
        verify(clusterJobService).assignJob(1L, request);
    }

    @Test
    void updateJob_shouldReturnUpdated() {
        ClusterJobDTO request = new ClusterJobDTO(null, 10L, 5, false);
        ClusterJobDTO updated = new ClusterJobDTO(1L, 10L, 5, false);
        when(clusterJobService.updateJob(1L, 10L, request)).thenReturn(updated);

        ResponseEntity<ClusterJobDTO> response = clusterJobController.updateJob(1L, 10L, request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().priority()).isEqualTo(5);
        assertThat(response.getBody().enabled()).isFalse();
        verify(clusterJobService).updateJob(1L, 10L, request);
    }

    @Test
    void deleteJob_shouldReturnNoContent() {
        ResponseEntity<Void> response = clusterJobController.deleteJob(1L, 10L);

        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(clusterJobService).deleteJob(1L, 10L);
    }

}
