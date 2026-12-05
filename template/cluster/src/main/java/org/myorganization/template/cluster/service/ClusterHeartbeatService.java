package org.myorganization.template.cluster.service;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import org.myorganization.template.cluster.HeartbeatClusterService;
import org.myorganization.template.core.helper.NodePropertiesJsonCodec;
import org.myorganization.template.core.helper.SensitivePropertyMasker;
import org.myorganization.template.core.node.NodeEnvironmentProbe;
import org.myorganization.template.core.repository.ClusterJobRepository;
import org.myorganization.template.core.repository.ClusterNodeRepository;
import org.myorganization.template.core.repository.ClusterTaskRepository;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.entity.ClusterJob;
import org.myorganization.template.domain.entity.ClusterJobPK;
import org.myorganization.template.domain.entity.ClusterNode;
import org.myorganization.template.domain.entity.ClusterTask;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.NodeStatus;
import org.myorganization.template.domain.enums.OperationType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Cluster node lifecycle operations required by the heartbeat worker:
 * registration on startup, periodic heartbeat, dead node detection and master
 * election.
 * <p>
 * Implements {@link HeartbeatClusterService}. The read/administration operations
 * over nodes and blocks live in {@code ClusterNodeService} (core module).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClusterHeartbeatService implements HeartbeatClusterService {

    private static final long DEAD_NODE_TIMEOUT_MINUTES = 5;
    private static final String CLUSTER_NODE = "ClusterNode";
    private static final String SYSTEM_USER = "SYSTEM";
    private static final String NODES_TASK = "NODOS";
    private static final String NODES_TASK_DESCRIPTION =
            "Gestión de nodos del clúster (heartbeat, detección de nodos caídos, elección de master)";
    private static final int DEFAULT_PRIORITY = 1;

    private final ClusterNodeRepository clusterNodeRepository;
    private final ClusterTaskRepository clusterTaskRepository;
    private final ClusterJobRepository clusterJobRepository;
    private final AuditService auditService;
    private final NodeEnvironmentProbe environmentProbe;

    /**
     * Auto-registers the current node on startup.
     * If a node with the current hostname exists, updates it; otherwise creates a new one.
     */
    @Override
    @Transactional
    public void registerNode() {
        String hostname = getHostname();
        String ip = getIpAddress();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        clusterNodeRepository.findByHostname(hostname).ifPresentOrElse(
                existingNode -> {
                    existingNode.setStatus(NodeStatus.ACTIVE);
                    existingNode.setIp(ip);
                    existingNode.setUsedMemory(getUsedMemory());
                    existingNode.setFreeMemory(getFreeMemory());
                    existingNode.setTotalMemory(getTotalMemory());
                    existingNode.setStartedAt(now);
                    existingNode.setLastModifiedAt(now);
                    applyExtendedInfo(existingNode);
                    clusterNodeRepository.save(existingNode);
                    assignNodesTask(existingNode);
                    log.info("Cluster node re-registered: hostname={}", hostname);
                    auditService.log(new AuditLogEntry(
                            SYSTEM_USER, OperationType.UPDATE, AuditSection.CLUSTER,
                            existingNode.getId().toString(), CLUSTER_NODE,
                            "Node re-registered: hostname=" + hostname + ", ip=" + ip));
                },
                () -> {
                    ClusterNode newNode = new ClusterNode();
                    newNode.setHostname(hostname);
                    newNode.setIp(ip);
                    newNode.setStatus(NodeStatus.ACTIVE);
                    newNode.setMaster(false);
                    newNode.setUsedMemory(getUsedMemory());
                    newNode.setFreeMemory(getFreeMemory());
                    newNode.setTotalMemory(getTotalMemory());
                    newNode.setStartedAt(now);
                    applyExtendedInfo(newNode);
                    ClusterNode saved = clusterNodeRepository.save(newNode);
                    assignNodesTask(saved);
                    log.info("Cluster node registered: hostname={}", hostname);
                    auditService.log(new AuditLogEntry(
                            SYSTEM_USER, OperationType.CREATE, AuditSection.CLUSTER,
                            saved.getId().toString(), CLUSTER_NODE,
                            "Node registered: hostname=" + hostname + ", ip=" + ip));
                }
        );
    }

    /**
     * Periodic heartbeat: updates the current node's status, memory, and lastModifiedAt.
     */
    @Override
    @Transactional
    public void heartbeat() {
        String hostname = getHostname();

        ClusterNode node = clusterNodeRepository.findByHostname(hostname).orElse(null);
        if (node == null) {
            log.error("FATAL: Own cluster node not found by hostname: {}", hostname);
            return;
        }

        node.setStatus(NodeStatus.ACTIVE);
        node.setUsedMemory(getUsedMemory());
        node.setFreeMemory(getFreeMemory());
        node.setTotalMemory(getTotalMemory());
        applyFileSystem(node);
        node.setLastModifiedAt(OffsetDateTime.now(ZoneOffset.UTC));
        clusterNodeRepository.save(node);
    }

    /**
     * Detects nodes with lastModifiedAt older than 5 minutes and marks them as DEAD.
     *
     * @return list of hostnames of nodes that were marked as DEAD
     */
    @Override
    @Transactional
    public List<String> detectDeadNodes() {
        OffsetDateTime threshold = OffsetDateTime.now(ZoneOffset.UTC)
                .minusMinutes(DEAD_NODE_TIMEOUT_MINUTES);

        List<ClusterNode> deadNodes = clusterNodeRepository
                .findByStatusAndLastModifiedAtBefore(NodeStatus.ACTIVE, threshold);

        List<String> deadHostnames = new ArrayList<>();
        for (ClusterNode node : deadNodes) {
            node.setStatus(NodeStatus.INACTIVE);
            clusterNodeRepository.save(node);
            deadHostnames.add(node.getHostname());
            log.warn("Cluster node marked as DEAD: hostname={}, id={}", node.getHostname(), node.getId());
            auditService.log(new AuditLogEntry(
                    SYSTEM_USER, OperationType.UPDATE, AuditSection.CLUSTER,
                    node.getId().toString(), CLUSTER_NODE,
                    "Node marked as INACTIVE: hostname=" + node.getHostname()));
        }
        return deadHostnames;
    }

    /**
     * Auto-elects a master if no ALIVE node with master=true exists.
     * Elects the node running the check (e.g. when the previous master died), falling back to the first ACTIVE node by id.
     */
    @Override
    @Transactional
    public void electMaster() {
        List<ClusterNode> masters = clusterNodeRepository
                .findByMasterTrueAndStatusOrderByIdAsc(NodeStatus.ACTIVE);
        if (masters.isEmpty()) {
            // Prefer the node running this check; fall back to the lowest-id ACTIVE node.
            clusterNodeRepository.findByHostname(getHostname())
                    .filter(n -> n.getStatus() == NodeStatus.ACTIVE)
                    .or(() -> clusterNodeRepository.findFirstByStatusOrderByIdAsc(NodeStatus.ACTIVE))
                    .ifPresent(candidate -> {
                        clusterNodeRepository.deactivateAllMasters();
                        candidate.setMaster(true);
                        clusterNodeRepository.save(candidate);
                        log.info("Cluster master elected: hostname={}, id={}",
                                candidate.getHostname(), candidate.getId());
                    });
            return;
        }
        // Self-heal: enforce the single-master invariant, keeping the lowest id.
        for (ClusterNode extra : masters.subList(1, masters.size())) {
            extra.setMaster(false);
            clusterNodeRepository.save(extra);
            log.warn("Duplicate cluster master demoted: hostname={}, id={}",
                    extra.getHostname(), extra.getId());
        }
    }

    // =====================================================================
    // Private helpers
    // =====================================================================

    /** Associates the node with the NODOS task (priority 1, enabled) if not already associated. */
    private void assignNodesTask(ClusterNode node) {
        ClusterTask task = clusterTaskRepository.findByName(NODES_TASK).orElseGet(this::createNodesTask);
        ClusterJobPK pk = new ClusterJobPK(node.getId(), task.getId());
        if (clusterJobRepository.existsById(pk)) {
            return;
        }
        ClusterJob job = new ClusterJob();
        job.setId(pk);
        job.setClusterNode(node);
        job.setClusterTask(task);
        job.setPriority(DEFAULT_PRIORITY);
        job.setEnabled(Boolean.TRUE);
        clusterJobRepository.save(job);
        log.info("Cluster node {} associated to task {} with priority {}", node.getHostname(), NODES_TASK, DEFAULT_PRIORITY);
    }

    private ClusterTask createNodesTask() {
        ClusterTask task = new ClusterTask();
        task.setName(NODES_TASK);
        task.setDescription(NODES_TASK_DESCRIPTION);
        task.setNodes(1);
        task.setMinNodes(1);
        ClusterTask saved = clusterTaskRepository.save(task);
        log.info("Cluster task {} not found; created", NODES_TASK);
        return saved;
    }

    /** Applies processors, filesystem and masked properties (registration only). */
    private void applyExtendedInfo(ClusterNode node) {
        int processors = environmentProbe.availableProcessors();
        if (processors >= 1) {
            node.setProcessors(processors);
        } else if (node.getProcessors() == null) {
            throw new IllegalStateException("Invalid processor count: " + processors);
        }
        applyFileSystem(node);
        node.setJvmProperties(storeProperties("JVM_Properties", node.getHostname(),
                environmentProbe::jvmProperties));
        node.setEnvironmentProperties(storeProperties("Environment_Properties", node.getHostname(),
                environmentProbe::environmentVariables));
    }

    private void applyFileSystem(ClusterNode node) {
        try {
            NodeEnvironmentProbe.FileSystemSpace space = environmentProbe.fileSystemSpace();
            node.setFsTotalSpace(space.total());
            node.setFsFreeSpace(space.free());
            node.setFsUsableSpace(space.usable());
            node.setFilesystem(space.filesystem());
        } catch (RuntimeException e) {
            log.warn("Unable to read filesystem space: hostname={}, cause={}", node.getHostname(), e.toString());
            node.setFsTotalSpace(null);
            node.setFsFreeSpace(null);
            node.setFsUsableSpace(null);
            node.setFilesystem(null);
        }
    }

    private String storeProperties(String label, String hostname, Supplier<Map<String, String>> source) {
        Map<String, String> masked;
        try {
            masked = SensitivePropertyMasker.mask(source.get());
        } catch (RuntimeException e) {
            log.error("Unable to mask {} properties: hostname={}", label, hostname);
            return null;
        }
        Optional<String> json;
        try {
            json = NodePropertiesJsonCodec.toJson(masked);
        } catch (RuntimeException e) {
            json = Optional.empty();
        }
        if (json.isEmpty()) {
            log.warn("Unable to store {}: serialization failed or exceeds size limit, hostname={}", label, hostname);
            return null;
        }
        return json.get();
    }

    private String getHostname() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            log.error("Unable to determine hostname", e);
            return "unknown";
        }
    }

    private String getIpAddress() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
            log.error("Unable to determine IP address", e);
            return "0.0.0.0";
        }
    }

    private Long getUsedMemory() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private Long getFreeMemory() {
        return Runtime.getRuntime().freeMemory();
    }

    private Long getTotalMemory() {
        return Runtime.getRuntime().totalMemory();
    }
}
