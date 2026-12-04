package org.myorganization.template.core.service;

import java.util.List;

import java.util.Map;

import org.myorganization.template.core.helper.NodePropertiesJsonCodec;
import org.myorganization.template.core.repository.ClusterBlockRepository;
import org.myorganization.template.core.repository.ClusterNodeRepository;
import org.myorganization.template.domain.criteria.ClusterBlockCriteria;
import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.domain.entity.ClusterNode;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.MethodNotAllowedException;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/**
 * Service for cluster node and block management.
 * <p>
 * Nodes are auto-registered by the system on startup and updated via heartbeat
 * (see {@code ClusterHeartbeatService} in the cluster module).
 * Only the master flag is editable via the API.
 * Blocks are read-only from the API perspective.
 */
@Service
public class ClusterNodeService {

    private static final String CLUSTER_NODE = "ClusterNode";

    private final ClusterNodeRepository clusterNodeRepository;
    private final ClusterBlockService clusterBlockService;

    public ClusterNodeService(ClusterNodeRepository clusterNodeRepository,
                              ClusterBlockRepository clusterBlockRepository) {
        this.clusterNodeRepository = clusterNodeRepository;
        this.clusterBlockService = new ClusterBlockService(clusterBlockRepository);
    }

    // =====================================================================
    // Node operations
    // =====================================================================

    /**
     * Lists all cluster nodes.
     *
     * @return list of all cluster nodes as DTOs
     */
    @Transactional(readOnly = true)
    public List<ClusterNodeDTO> findAllNodes() {
        return clusterNodeRepository.findAll().stream()
                .map(this::toNodeSummaryDTO)
                .toList();
    }

    /**
     * Finds a cluster node by its identifier.
     *
     * @param id the node identifier
     * @return the node as a DTO
     * @throws EntityNotFoundException if no node exists with the given id
     */
    @Transactional(readOnly = true)
    public ClusterNodeDTO findNodeById(Long id) {
        ClusterNode node = clusterNodeRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(CLUSTER_NODE, id));
        return toNodeDetailDTO(node);
    }

    /**
     * Sets a node as the cluster master, deactivating the previous master.
     * Ensures the single-master invariant: only one node can be master at any time.
     *
     * @param id the node identifier to designate as master
     * @return the updated node as a DTO
     * @throws EntityNotFoundException if no node exists with the given id
     */
    @Transactional
    public ClusterNodeDTO setMaster(Long id) {
        ClusterNode node = clusterNodeRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(CLUSTER_NODE, id));

        clusterNodeRepository.deactivateAllMasters();
        node.setMaster(true);

        ClusterNode saved = clusterNodeRepository.save(node);
        return toNodeSummaryDTO(saved);
    }

    /**
     * Rejects node creation. Nodes are auto-registered by the system only.
     *
     * @param dto ignored
     * @throws MethodNotAllowedException always
     */
    public ClusterNodeDTO createNode(ClusterNodeDTO dto) {
        throw new MethodNotAllowedException("Cluster node creation is not allowed. Nodes are auto-registered by the system.");
    }

    /**
     * Rejects node deletion. Nodes cannot be removed via the API.
     *
     * @param id ignored
     * @throws MethodNotAllowedException always
     */
    public void deleteNode(Long id) {
        throw new MethodNotAllowedException("Cluster node deletion is not allowed.");
    }

    // =====================================================================
    // Block operations
    // =====================================================================

    /**
     * Finds blocks matching the given criteria with pagination.
     *
     * @param criteria the filter criteria (name) and pageable
     * @return a page of block DTOs
     */
    @Transactional(readOnly = true)
    public Page<ClusterBlockDTO> findBlocksByCriteria(ClusterBlockCriteria criteria) {
        return clusterBlockService.findByCriteria(criteria);
    }

    /**
     * Counts blocks matching the given criteria.
     *
     * @param criteria the filter criteria (name)
     * @return the total count of matching blocks
     */
    @Transactional(readOnly = true)
    public long countBlocksByCriteria(ClusterBlockCriteria criteria) {
        return clusterBlockService.countByCriteria(criteria);
    }

    /**
     * Finds a cluster block by its identifier.
     *
     * @param id the block identifier
     * @return the block as a DTO
     * @throws EntityNotFoundException if no block exists with the given id
     */
    @Transactional(readOnly = true)
    public ClusterBlockDTO findBlockById(Long id) {
        return clusterBlockService.findById(id);
    }

    /**
     * Rejects block creation. Blocks are managed exclusively by the system.
     *
     * @param dto ignored
     * @throws MethodNotAllowedException always
     */
    public ClusterBlockDTO createBlock(ClusterBlockDTO dto) {
        throw new MethodNotAllowedException("Cluster block creation is not allowed. Blocks are managed by the system.");
    }

    /**
     * Rejects block update. Blocks are managed exclusively by the system.
     *
     * @param id  ignored
     * @param dto ignored
     * @throws MethodNotAllowedException always
     */
    public ClusterBlockDTO updateBlock(Long id, ClusterBlockDTO dto) {
        throw new MethodNotAllowedException("Cluster block update is not allowed. Blocks are managed by the system.");
    }

    /**
     * Rejects block deletion. Blocks are managed exclusively by the system.
     *
     * @param id ignored
     * @throws MethodNotAllowedException always
     */
    public void deleteBlock(Long id) {
        throw new MethodNotAllowedException("Cluster block deletion is not allowed. Blocks are managed by the system.");
    }

    // =====================================================================
    // Private helpers
    // =====================================================================

    private ClusterNodeDTO toNodeSummaryDTO(ClusterNode node) {
        return buildDTO(node, null, null);
    }

    private ClusterNodeDTO toNodeDetailDTO(ClusterNode node) {
        return buildDTO(node,
                NodePropertiesJsonCodec.fromJson(node.getJvmProperties()),
                NodePropertiesJsonCodec.fromJson(node.getEnvironmentProperties()));
    }

    private ClusterNodeDTO buildDTO(ClusterNode node, Map<String, String> jvm, Map<String, String> env) {
        boolean detail = jvm != null;
        return new ClusterNodeDTO(
                node.getId(),
                node.getStatus(),
                node.getHostname(),
                node.getIp(),
                node.getMaster(),
                node.getUsedMemory(),
                node.getFreeMemory(),
                node.getTotalMemory(),
                node.getStartedAt(),
                node.getLastModifiedAt(),
                detail ? node.getProcessors() : null,
                detail ? node.getFsTotalSpace() : null,
                detail ? node.getFsFreeSpace() : null,
                detail ? node.getFsUsableSpace() : null,
                detail ? node.getFilesystem() : null,
                jvm,
                env
        );
    }
}
