package org.myorganization.template.cluster.service;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

import org.myorganization.template.cluster.AbstractClusterWorker.CandidateInfo;
import org.myorganization.template.cluster.AbstractClusterWorker.ClusterWorkerAuditPort;
import org.myorganization.template.cluster.AbstractClusterWorker.ClusterWorkerLockPort;
import org.myorganization.template.cluster.AbstractClusterWorker.ClusterWorkerTaskPort;
import org.myorganization.template.cluster.AbstractClusterWorker.JobInfo;
import org.myorganization.template.cluster.AbstractClusterWorker.TaskInfo;
import org.myorganization.template.core.repository.ClusterJobRepository;
import org.myorganization.template.core.repository.ClusterNodeRepository;
import org.myorganization.template.core.repository.ClusterTaskRepository;
import org.myorganization.template.core.service.AuditService;
import org.myorganization.template.domain.dto.AuditLogEntry;
import org.myorganization.template.domain.entity.ClusterJob;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.NodeStatus;
import org.myorganization.template.domain.enums.OperationType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Implements the ports required by {@link org.myorganization.template.cluster.AbstractClusterWorker}
 * on top of the core repositories and {@link ClusterLockService}.
 */
@Service
@RequiredArgsConstructor
public class ClusterWorkerPortsService implements ClusterWorkerTaskPort, ClusterWorkerLockPort, ClusterWorkerAuditPort {

    private final ClusterTaskRepository taskRepository;
    private final ClusterNodeRepository nodeRepository;
    private final ClusterJobRepository jobRepository;
    private final ClusterLockService lockService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public TaskInfo findTaskByName(String name) {
        return taskRepository.findByName(name)
                .map(t -> new TaskInfo(t.getId(), t.getName(),
                        t.getNodes() != null ? t.getNodes() : 1,
                        t.getMinNodes() != null ? t.getMinNodes() : 1))
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Long getCurrentNodeId() {
        try {
            return nodeRepository.findByHostname(InetAddress.getLocalHost().getHostName())
                    .map(n -> n.getId())
                    .orElse(null);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public JobInfo findJobForNodeAndTask(Long nodeId, Long taskId) {
        return jobRepository.findByClusterNodeIdOrderByPriorityAsc(nodeId).stream()
                .filter(j -> j.getId().getClusterTaskId().equals(taskId))
                .findFirst()
                .map(j -> new JobInfo(nodeId, taskId, priorityOf(j), Boolean.TRUE.equals(j.getEnabled())))
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public long countAliveNodes() {
        return nodeRepository.findByStatus(NodeStatus.ACTIVE).size();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CandidateInfo> findEnabledCandidatesForTask(Long taskId) {
        return jobRepository.findByClusterTaskIdOrderByPriorityAsc(taskId).stream()
                .filter(j -> Boolean.TRUE.equals(j.getEnabled()))
                .map(j -> new CandidateInfo(j.getId().getClusterNodeId(), priorityOf(j),
                        j.getClusterNode().getStatus() == NodeStatus.ACTIVE))
                .toList();
    }

    @Override
    public void acquireLock(String resourceName) {
        lockService.acquireLock(resourceName);
    }

    @Override
    public void releaseLock(String resourceName) {
        lockService.releaseLock(resourceName);
    }

    @Override
    public void recordWarning(String taskName, String messageKey, Object... args) {
        auditService.log(AuditLogEntry.ofMessage(
                "SYSTEM", OperationType.EXECUTE, AuditSection.CLUSTER,
                taskName, "ClusterTask", messageKey, args));
    }

    private static int priorityOf(ClusterJob job) {
        return job.getPriority() != null ? job.getPriority() : Integer.MAX_VALUE;
    }
}


