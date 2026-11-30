package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.domain.dto.ClusterJobDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * REST controller for cluster jobs (task assignments per node).
 */
@RequestMapping("/api/v1/administration/cluster")
public interface ClusterJobController {

    // =====================================================================
    // Node job endpoints
    // =====================================================================

    /**
     * Lists the jobs (task assignments) of a node, ordered by priority.
     *
     * @param nodeId the node identifier
     * @return 200 OK with the list of jobs
     */
    @GetMapping("/nodes/{nodeId}/jobs")
    ResponseEntity<List<ClusterJobDTO>> findJobsByNode(@PathVariable Long nodeId);

    /**
     * Assigns a task to a node, creating a new job.
     *
     * @param nodeId the node identifier
     * @param dto    the job data
     * @return 201 Created with the created job
     */
    @PostMapping("/nodes/{nodeId}/jobs")
    ResponseEntity<ClusterJobDTO> assignJob(@PathVariable Long nodeId,
                                                   @RequestBody ClusterJobDTO dto);

    /**
     * Updates a job (priority and/or enabled flag) of a node.
     *
     * @param nodeId the node identifier
     * @param taskId the task identifier
     * @param dto    the job data
     * @return 200 OK with the updated job
     */
    @PutMapping("/nodes/{nodeId}/jobs/{taskId}")
    ResponseEntity<ClusterJobDTO> updateJob(@PathVariable Long nodeId,
                                                   @PathVariable Long taskId,
                                                   @RequestBody ClusterJobDTO dto);

    /**
     * Removes a job (task assignment) from a node.
     *
     * @param nodeId the node identifier
     * @param taskId the task identifier
     * @return 204 No Content
     */
    @DeleteMapping("/nodes/{nodeId}/jobs/{taskId}")
    ResponseEntity<Void> deleteJob(@PathVariable Long nodeId, @PathVariable Long taskId);

}
