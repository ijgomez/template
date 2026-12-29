package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.enums.NodeStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.RequestParam;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.webapp.dto.SetMasterRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * REST controller for cluster nodes administration.
 * <p>
 * Exposes read-only endpoints for cluster nodes, plus a PATCH endpoint
 * to designate a node as master. Node creation and deletion are not allowed (405).
 */
@RequestMapping("/api/v1/administration/cluster")
public interface ClusterNodeController {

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
     * Exports the cluster nodes matching the filters as a CSV file (UTF-8 with BOM), with the
     * headers in the language of the user and dates in the user's time zone.
     *
     * @param hostname optional filter by hostname (partial match)
     * @param status   optional filter by node status
     * @param master   optional filter by master flag
     * @param pageable sort information (page and size are ignored)
     * @param ctx      export settings resolved from the {@code lang} and {@code timeZone} request parameters
     * @return 200 OK with the CSV file
     */
    @GetMapping("/nodes/export")
    ResponseEntity<byte[]> exportNodes(
            @RequestParam(required = false) String hostname,
            @RequestParam(required = false) NodeStatus status,
            @RequestParam(required = false) Boolean master,
            Pageable pageable,
            CsvContext ctx);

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

}
