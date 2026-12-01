package org.myorganization.template.webapp.controller;

import java.util.List;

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
