package org.myorganization.template.webapp.controller;

import java.util.List;
import java.util.Set;

import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.ClusterJobService;
import org.myorganization.template.core.service.ClusterService;
import org.myorganization.template.domain.criteria.ClusterBlockCriteria;
import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.myorganization.template.domain.dto.ClusterJobDTO;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.domain.dto.ClusterTaskDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.ClusterBlock_;
import org.myorganization.template.webapp.dto.SetMasterRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ClusterController}.
 */
@RestController
@RequiredArgsConstructor
public class ClusterControllerImpl implements ClusterController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
    		BaseEntity_.ID, ClusterBlock_.NAME, ClusterBlock_.START_DATE, ClusterBlock_.AVG_TIME,
            ClusterBlock_.MIN_TIME, ClusterBlock_.MAX_TIME, ClusterBlock_.TOTAL);

    private final ClusterService clusterService;
    private final ClusterJobService clusterJobService;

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

    // =====================================================================
    // Task endpoints
    // =====================================================================

    @Override
    public ResponseEntity<List<ClusterTaskDTO>> findAllTasks() {
        List<ClusterTaskDTO> tasks = clusterJobService.findAllTasks();
        return ResponseEntity.ok(tasks);
    }

    // =====================================================================
    // Block endpoints
    // =====================================================================

    @Override
    public ResponseEntity<Page<ClusterBlockDTO>> findAllBlocks(
            String name,
            Pageable pageable) {

        ClusterBlockCriteria criteria = new ClusterBlockCriteria(name);
        Page<ClusterBlockDTO> page = clusterService.findBlocksByCriteria(criteria,
                SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return ResponseEntity.ok(page);
    }

    @Override
    public ResponseEntity<Long> countBlocks(String name) {
        ClusterBlockCriteria criteria = new ClusterBlockCriteria(name);
        long total = clusterService.countBlocksByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<ClusterBlockDTO> findBlockById(Long id) {
        ClusterBlockDTO block = clusterService.findBlockById(id);
        return ResponseEntity.ok(block);
    }

}
