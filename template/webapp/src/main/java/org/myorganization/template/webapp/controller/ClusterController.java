package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.myorganization.template.domain.dto.ClusterJobDTO;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.myorganization.template.webapp.dto.SetMasterRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * REST controller for cluster administration.
 * <p>
 * Exposes read-only endpoints for cluster nodes and blocks, plus a PATCH endpoint
 * to designate a node as master. Node creation and deletion are not allowed (405).
 * Block management is read-only from the API perspective.
 */
@RequestMapping("/api/v1/administration/cluster")
public interface ClusterController {

    // =====================================================================
    // Node endpoints
    // =====================================================================

    /**
     * Lists all cluster nodes.
     *
     * @return 200 OK with the list of cluster nodes
     */
    @GetMapping("/nodes")
    ResponseEntity<List<ClusterNodeDTO>> findAllNodes();

    /**
     * Retrieves a cluster node by its identifier.
     *
     * @param id the node identifier
     * @return 200 OK with the node, or 404 if not found
     */
    @GetMapping("/nodes/{id}")
    ResponseEntity<ClusterNodeDTO> findNodeById(@PathVariable Long id);

    /**
     * Updates the master flag of a cluster node.
     * <p>
     * Only the {@code master} field can be modified via this endpoint.
     * Setting master to true deactivates the previous master node.
     *
     * @param id      the node identifier
     * @param request the request body containing the master flag
     * @return 200 OK with the updated node
     */
    @PatchMapping("/nodes/{id}")
    ResponseEntity<ClusterNodeDTO> updateMaster(@PathVariable Long id,
                                                       @RequestBody SetMasterRequest request);

    /**
     * Rejects node creation with 405 Method Not Allowed.
     * Nodes are auto-registered by the system.
     *
     * @param dto ignored
     * @return 405 Method Not Allowed (thrown by service)
     */
    @PostMapping("/nodes")
    ResponseEntity<ClusterNodeDTO> createNode(@RequestBody ClusterNodeDTO dto);

    /**
     * Rejects node deletion with 405 Method Not Allowed.
     * Nodes cannot be removed via the API.
     *
     * @param id ignored
     * @return 405 Method Not Allowed (thrown by service)
     */
    @DeleteMapping("/nodes/{id}")
    ResponseEntity<Void> deleteNode(@PathVariable Long id);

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

    // =====================================================================
    // Block endpoints
    // =====================================================================

    /**
     * Lists cluster blocks with pagination and optional filters.
     *
     * @param name     optional filter by block name (partial match)
     * @param pageable pagination parameters (page, size, sort)
     * @return 200 OK with paginated block list
     */
    @GetMapping("/blocks")
    ResponseEntity<Page<ClusterBlockDTO>> findAllBlocks(
            @RequestParam(required = false) String name,
            Pageable pageable);

    /**
     * Counts cluster blocks matching the given filters.
     *
     * @param name optional filter by block name (partial match)
     * @return 200 OK with the total count
     */
    @GetMapping("/blocks/count")
    ResponseEntity<Long> countBlocks(@RequestParam(required = false) String name);

    /**
     * Retrieves a cluster block by its identifier.
     *
     * @param id the block identifier
     * @return 200 OK with the block, or 404 if not found
     */
    @GetMapping("/blocks/{id}")
    ResponseEntity<ClusterBlockDTO> findBlockById(@PathVariable Long id);

}
