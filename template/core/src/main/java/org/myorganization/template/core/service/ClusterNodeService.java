package org.myorganization.template.core.service;

import java.util.Comparator;
import java.util.List;

import java.util.Map;

import org.myorganization.template.core.helper.NodePropertiesJsonCodec;
import org.myorganization.template.core.repository.ClusterBlockRepository;
import org.myorganization.template.core.repository.ClusterNodeRepository;
import org.myorganization.template.core.helper.csv.CsvColumn;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.myorganization.template.core.helper.csv.CsvExporter;
import org.myorganization.template.domain.criteria.ClusterBlockCriteria;
import org.myorganization.template.domain.criteria.ClusterNodeCriteria;
import org.myorganization.template.domain.dto.ClusterBlockDTO;
import org.myorganization.template.domain.dto.ClusterNodeDTO;
import org.myorganization.template.domain.entity.ClusterNode;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.MethodNotAllowedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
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
        return loadNodeSummaries();
    }

    private List<ClusterNodeDTO> loadNodeSummaries() {
        return clusterNodeRepository.findAll().stream()
                .map(this::toNodeSummaryDTO)
                .toList();
    }

    /**
     * Exports the cluster nodes matching the criteria as a CSV file. Nodes are filtered and sorted
     * in memory (there are only a few) using the sort of the criteria's pageable.
     *
     * @param criteria the filter criteria (hostname, status, master) and sort
     * @param ctx      export settings (language, time zone, separator, row limit)
     * @return the CSV file content
     */
    @Transactional(readOnly = true)
    public byte[] exportNodesCsv(ClusterNodeCriteria criteria, CsvContext ctx) {
        String hostname = criteria.getHostname() == null ? "" : criteria.getHostname().trim().toLowerCase();
        Comparator<ClusterNodeDTO> order = nodeComparator(
                criteria.getPageable() != null ? criteria.getPageable().getSort() : Sort.unsorted());
        List<ClusterNodeDTO> rows = loadNodeSummaries().stream()
                .filter(n -> hostname.isEmpty() || n.hostname().toLowerCase().contains(hostname))
                .filter(n -> criteria.getStatus() == null || criteria.getStatus() == n.status())
                .filter(n -> criteria.getMaster() == null || criteria.getMaster().equals(n.master()))
                .sorted(order)
                .toList();
        return CsvExporter.write(rows, List.of(
                CsvColumn.<ClusterNodeDTO>of("nodes.hostname", ClusterNodeDTO::hostname),
                CsvColumn.<ClusterNodeDTO>of("nodes.ip", ClusterNodeDTO::ip),
                CsvColumn.<ClusterNodeDTO>of("nodes.status", ClusterNodeDTO::status),
                CsvColumn.<ClusterNodeDTO>of("nodes.master", n -> Boolean.TRUE.equals(n.master())),
                CsvColumn.<ClusterNodeDTO>of("nodes.startedAt", ClusterNodeDTO::startedAt),
                CsvColumn.<ClusterNodeDTO>of("nodes.lastModifiedAt", ClusterNodeDTO::lastModifiedAt),
                CsvColumn.<ClusterNodeDTO>of("nodes.usedMemoryGb", n -> toGb(n.usedMemory())),
                CsvColumn.<ClusterNodeDTO>of("nodes.totalMemoryGb", n -> toGb(n.totalMemory())),
                CsvColumn.<ClusterNodeDTO>of("nodes.freeMemoryPercent", ClusterNodeService::freePercent)), ctx);
    }

    /**
     * Exports the cluster blocks matching the criteria as a CSV file.
     *
     * @param criteria the filter criteria (name) and sort
     * @param ctx      export settings (language, time zone, separator, row limit)
     * @return the CSV file content
     */
    @Transactional(readOnly = true)
    public byte[] exportBlocksCsv(ClusterBlockCriteria criteria, CsvContext ctx) {
        return clusterBlockService.exportCsv(criteria, ctx);
    }

    private static String toGb(Long bytes) {
        return String.format(java.util.Locale.ROOT, "%.2f", (bytes == null ? 0L : bytes) / 1_073_741_824.0);
    }

    private static double freeRatio(ClusterNodeDTO node) {
        long total = node.totalMemory() == null ? 0L : node.totalMemory();
        long used = node.usedMemory() == null ? 0L : node.usedMemory();
        return total > 0 ? (total - used) * 100.0 / total : 0.0;
    }

    private static String freePercent(ClusterNodeDTO node) {
        return String.format(java.util.Locale.ROOT, "%.1f%%", freeRatio(node));
    }

    /** Builds a comparator for the sortable node fields; unknown fields are ignored. */
    private static Comparator<ClusterNodeDTO> nodeComparator(Sort sort) {
        Comparator<ClusterNodeDTO> result = Comparator.comparing(ClusterNodeDTO::hostname,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        boolean first = true;
        for (Sort.Order o : sort) {
            Comparator<ClusterNodeDTO> next = switch (o.getProperty()) {
                case "hostname" -> nullSafe(ClusterNodeDTO::hostname);
                case "ip" -> nullSafe(ClusterNodeDTO::ip);
                case "status" -> nullSafe(n -> n.status() == null ? null : n.status().name());
                case "master" -> nullSafe(n -> Boolean.TRUE.equals(n.master()) ? 1 : 0);
                case "startedAt" -> nullSafe(ClusterNodeDTO::startedAt);
                case "lastModifiedAt" -> nullSafe(ClusterNodeDTO::lastModifiedAt);
                case "usedMemory" -> nullSafe(ClusterNodeDTO::usedMemory);
                case "totalMemory" -> nullSafe(ClusterNodeDTO::totalMemory);
                case "freeMemoryPercent" -> nullSafe(ClusterNodeService::freeRatio);
                default -> null;
            };
            if (next == null) {
                continue;
            }
            next = o.isAscending() ? next : next.reversed();
            result = first ? next : result.thenComparing(next);
            first = false;
        }
        return result;
    }

    private static <T extends Comparable<? super T>> Comparator<ClusterNodeDTO> nullSafe(
            java.util.function.Function<ClusterNodeDTO, T> key) {
        return Comparator.comparing(key, Comparator.nullsLast(Comparator.naturalOrder()));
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
