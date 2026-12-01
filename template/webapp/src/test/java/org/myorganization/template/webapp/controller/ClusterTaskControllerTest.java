package org.myorganization.template.webapp.controller;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.service.ClusterTaskService;
import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ClusterTaskControllerImpl}.
 */
class ClusterTaskControllerTest {

    private ClusterTaskService clusterTaskService;
    private ClusterTaskControllerImpl clusterTaskController;

    @BeforeEach
    void setUp() {
        clusterTaskService = mock(ClusterTaskService.class);
        clusterTaskController = new ClusterTaskControllerImpl(clusterTaskService);
    }

    @Test
    void findAllTasks_shouldReturnListOfTasks() {
        ClusterTaskDTO task = new ClusterTaskDTO(10L, "NODOS", "desc", 1, 1);
        when(clusterTaskService.findAllTasks()).thenReturn(List.of(task));

        ResponseEntity<List<ClusterTaskDTO>> response = clusterTaskController.findAllTasks();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().getFirst().name()).isEqualTo("NODOS");
        verify(clusterTaskService).findAllTasks();
    }

}
