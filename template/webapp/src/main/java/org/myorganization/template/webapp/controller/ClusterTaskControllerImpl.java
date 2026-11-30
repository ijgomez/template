package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.core.service.ClusterJobService;
import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ClusterTaskController}.
 */
@RestController
@RequiredArgsConstructor
public class ClusterTaskControllerImpl implements ClusterTaskController {

    private final ClusterJobService clusterJobService;

    // =====================================================================
    // Task endpoints
    // =====================================================================

    @Override
    public ResponseEntity<List<ClusterTaskDTO>> findAllTasks() {
        List<ClusterTaskDTO> tasks = clusterJobService.findAllTasks();
        return ResponseEntity.ok(tasks);
    }


}
