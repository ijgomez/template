package org.myorganization.template.webapp.controller;

import java.util.Set;

import org.myorganization.template.webapp.security.AuthenticatedUser;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.SortWhitelist;
import org.myorganization.template.core.service.ClusterNodeService;
import org.myorganization.template.domain.criteria.ClusterBlockCriteria;
import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.myorganization.template.domain.entity.BaseEntity_;
import org.myorganization.template.domain.entity.ClusterBlock_;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * REST controller implementation of {@link ClusterBlockController}.
 */
@RestController
@RequiredArgsConstructor
public class ClusterBlockControllerImpl implements ClusterBlockController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            BaseEntity_.ID, ClusterBlock_.NAME, ClusterBlock_.START_DATE, ClusterBlock_.AVG_TIME,
            ClusterBlock_.MIN_TIME, ClusterBlock_.MAX_TIME, ClusterBlock_.TOTAL);

    private final ClusterNodeService clusterNodeService;

    // =====================================================================
    // Block endpoints
    // =====================================================================

    @Override
    public ResponseEntity<Page<ClusterBlockDTO>> findAllBlocks(
            String name,
            Pageable pageable) {

        ClusterBlockCriteria criteria = new ClusterBlockCriteria(name);
        criteria.setLoggedUsername(AuthenticatedUser.username());

        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        Page<ClusterBlockDTO> page = clusterNodeService.findBlocksByCriteria(criteria);
        return ResponseEntity.ok(page);
    }

    @Override
    public ResponseEntity<Long> countBlocks(String name) {
        ClusterBlockCriteria criteria = new ClusterBlockCriteria(name);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        long total = clusterNodeService.countBlocksByCriteria(criteria);
        return ResponseEntity.ok(total);
    }

    @Override
    public ResponseEntity<ClusterBlockDTO> findBlockById(Long id) {
        ClusterBlockDTO block = clusterNodeService.findBlockById(id);
        return ResponseEntity.ok(block);
    }

    @Override
    public ResponseEntity<byte[]> export(
            String name,
            Pageable pageable,
            CsvContext ctx) {
        ClusterBlockCriteria criteria = new ClusterBlockCriteria(name);
        criteria.setLoggedUsername(AuthenticatedUser.username());
        criteria.setPageable(SortWhitelist.restrict(pageable, ALLOWED_SORT_FIELDS));
        return CsvResponse.of(clusterNodeService.exportBlocksCsv(criteria, ctx), "cluster_blocks");
    }
}
