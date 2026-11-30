package org.myorganization.template.webapp.controller;

import java.util.List;

import org.myorganization.template.core.service.ClusterJobService;
import org.myorganization.template.domain.dto.ClusterJobDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ClusterJobController}.
 */
@RestController
@RequiredArgsConstructor
public class ClusterJobControllerImpl implements ClusterJobController {

    private final ClusterJobService clusterJobService;

    // =====================================================================
    // Node job endpoints
    // =====================================================================

    @Override
    public ResponseEntity<List<ClusterJobDTO>> findJobsByNode(Long nodeId) {
        List<ClusterJobDTO> jobs = clusterJobService.findJobsByNode(nodeId);
        return ResponseEntity.ok(jobs);
    }

    @Override
    public ResponseEntity<ClusterJobDTO> assignJob(Long nodeId,
                                                   ClusterJobDTO dto) {
        ClusterJobDTO created = clusterJobService.assignJob(nodeId, dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public ResponseEntity<ClusterJobDTO> updateJob(Long nodeId,
                                                   Long taskId,
                                                   ClusterJobDTO dto) {
        ClusterJobDTO updated = clusterJobService.updateJob(nodeId, taskId, dto);
        return ResponseEntity.ok(updated);
    }

    @Override
    public ResponseEntity<Void> deleteJob(Long nodeId, Long taskId) {
        clusterJobService.deleteJob(nodeId, taskId);
        return ResponseEntity.noContent().build();
    }

}
