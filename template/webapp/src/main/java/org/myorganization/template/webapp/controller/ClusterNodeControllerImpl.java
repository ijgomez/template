package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.core.service.ClusterService;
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

    private final ClusterService clusterService;

    // =====================================================================
    // Node endpoints
    // =====================================================================

    @Override
    public ResponseEntity<List<ClusterNodeDTO>> findAllNodes() {
        List<ClusterNodeDTO> nodes = clusterService.findAllNodes();
        return ResponseEntity.ok(nodes);
    }

    @Override
    public ResponseEntity<ClusterNodeDTO> findNodeById(Long id) {
        ClusterNodeDTO node = clusterService.findNodeById(id);
        return ResponseEntity.ok(node);
    }

    @Override
    public ResponseEntity<ClusterNodeDTO> updateMaster(Long id,
                                                       SetMasterRequest request) {
        ClusterNodeDTO updated = clusterService.setMaster(id);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<ClusterNodeDTO> createNode(ClusterNodeDTO dto) {
        ClusterNodeDTO created = clusterService.createNode(dto);
        return ResponseEntity.ok(created);
    }

    @Override
    public ResponseEntity<Void> deleteNode(Long id) {
        clusterService.deleteNode(id);
        return ResponseEntity.noContent().build();
    }

}
