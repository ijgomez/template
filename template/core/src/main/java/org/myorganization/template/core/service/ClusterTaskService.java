package org.myorganization.template.core.service;

import java.util.List;

import org.myorganization.template.core.repository.ClusterTaskRepository;
import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.myorganization.template.domain.entity.ClusterTask;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Service exposing the cluster task catalog (read-only).
 */
@Service
@RequiredArgsConstructor
public class ClusterTaskService {

    private final ClusterTaskRepository clusterTaskRepository;

    /**
     * Lists all cluster task definitions (catalog).
     *
     * @return all cluster tasks as DTOs
     */
    @Transactional(readOnly = true)
    public List<ClusterTaskDTO> findAllTasks() {
        return clusterTaskRepository.findAll().stream()
                .map(this::toTaskDTO)
                .toList();
    }

    private ClusterTaskDTO toTaskDTO(ClusterTask task) {
        return new ClusterTaskDTO(
                task.getId(),
                task.getName(),
                task.getDescription(),
                task.getNodes(),
                task.getMinNodes()
        );
    }
}
