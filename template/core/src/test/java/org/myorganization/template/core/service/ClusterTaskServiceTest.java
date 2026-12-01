package org.myorganization.template.core.service;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.core.repository.ClusterTaskRepository;
import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.myorganization.template.domain.entity.ClusterTask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClusterTaskServiceTest {

    @Mock
    private ClusterTaskRepository clusterTaskRepository;

    private ClusterTaskService clusterTaskService;

    @BeforeEach
    void setUp() {
        clusterTaskService = new ClusterTaskService(clusterTaskRepository);
    }

    @Test
    @DisplayName("findAllTasks: returns all tasks as DTOs")
    void findAllTasks_returnsTasks() {
        when(clusterTaskRepository.findAll()).thenReturn(List.of(task(10L), task(20L)));

        List<ClusterTaskDTO> result = clusterTaskService.findAllTasks();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).id()).isEqualTo(10L);
        assertThat(result.get(0).name()).isEqualTo("TASK-10");
    }

    private ClusterTask task(Long id) {
        ClusterTask task = new ClusterTask();
        task.setId(id);
        task.setName("TASK-" + id);
        task.setDescription("desc-" + id);
        task.setNodes(1);
        task.setMinNodes(1);
        return task;
    }
}
