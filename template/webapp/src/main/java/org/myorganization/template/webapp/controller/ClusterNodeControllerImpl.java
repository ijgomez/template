package org.myorganization.template.webapp.controller;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.domain.criteria.ClusterNodeCriteria;
import org.myorganization.template.domain.enums.NodeStatus;
import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.myorganization.template.core.service.ClusterNodeService;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.webapp.dto.SetMasterRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ClusterNodeController}.
 */
@RestController
@RequiredArgsConstructor
public class ClusterNodeControllerImpl implements ClusterNodeController {

    /** Node fields that clients may use to sort the node export. */
    private static final Set<String> ALLOWED_NODE_SORT_FIELDS = Set.of("hostname", "ip", "status", "master",
            "startedAt", "lastModifiedAt", "usedMemory", "totalMemory", "freeMemoryPercent");

    /** UI sort keys that differ from the node field names. */
    private static final Map<String, String> NODE_SORT_ALIASES =
            Map.of("usedMemoryGb", "usedMemory", "totalMemoryGb", "totalMemory");

    private final ClusterNodeService clusterNodeService;

    // =====================================================================
    // Node endpoints
    // =====================================================================

    @Override
    public ResponseEntity<List<ClusterNodeDTO>> findAllNodes() {
        List<ClusterNodeDTO> nodes = clusterNodeService.findAllNodes();
        return ResponseEntity.ok(nodes);
    }

    @Override
    public ResponseEntity<byte[]> exportNodes(String hostname, NodeStatus status, Boolean master,
            Pageable pageable, CsvContext ctx) {
        ClusterNodeCriteria criteria = new ClusterNodeCriteria(hostname, status, master);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_NODE_SORT_FIELDS, NODE_SORT_ALIASES));
        return CsvResponse.of(clusterNodeService.exportNodesCsv(criteria, ctx), "cluster-nodes");
    }

    @Override
    public ResponseEntity<ClusterNodeDTO> findNodeById(Long id) {
        ClusterNodeDTO node = clusterNodeService.findNodeById(id);
        return ResponseEntity.ok(node);
    }

    @Override
    public ResponseEntity<ClusterNodeDTO> updateMaster(Long id,
                                                       SetMasterRequest request) {
        ClusterNodeDTO updated = clusterNodeService.setMaster(id);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<ClusterNodeDTO> createNode(ClusterNodeDTO dto) {
        ClusterNodeDTO created = clusterNodeService.createNode(dto);
        return ResponseEntity.ok(created);
    }

    @Override
    public ResponseEntity<Void> deleteNode(Long id) {
        clusterNodeService.deleteNode(id);
        return ResponseEntity.noContent().build();
    }

}
