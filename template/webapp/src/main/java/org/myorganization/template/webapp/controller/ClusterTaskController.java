package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * REST controller for the cluster task catalog (read-only).
 */
@RequestMapping("/api/v1/administration/cluster")
public interface ClusterTaskController {

    // =====================================================================
    // Task endpoints
    // =====================================================================

    /**
     * Lists all cluster task definitions (catalog).
     *
     * @return 200 OK with the list of tasks
     */
    @GetMapping("/tasks")
    ResponseEntity<List<ClusterTaskDTO>> findAllTasks();

}
