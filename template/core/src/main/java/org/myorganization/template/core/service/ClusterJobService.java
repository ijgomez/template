package org.myorganization.template.core.service;

import java.util.List;

import org.myorganization.template.core.audit.AuditDetailContext;
import org.myorganization.template.core.audit.Auditable;
import org.myorganization.template.core.repository.ClusterJobRepository;
import org.myorganization.template.core.repository.ClusterNodeRepository;
import org.myorganization.template.core.repository.ClusterTaskRepository;
import org.myorganization.template.domain.dto.ClusterJobDTO;
import org.myorganization.template.domain.entity.ClusterJob;
import org.myorganization.template.domain.entity.ClusterJobPK;
import org.myorganization.template.domain.entity.ClusterNode;
import org.myorganization.template.domain.entity.ClusterTask;
import org.myorganization.template.domain.enums.AuditSection;
import org.myorganization.template.domain.enums.OperationType;
import org.myorganization.template.domain.exception.DuplicateEntityException;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Service for managing the assignment of cluster tasks to cluster nodes (ClusterJob).
 * <p>
 * Nodes themselves are read-only from the API perspective (auto-registered by the
 * system); this service only manages the jobs (task assignments) associated to a node
 * . Write operations are audited with {@link Auditable}. Since the audited entity id
 * is the composite {@code nodeId:taskId}, each method publishes it (and the detail)
 * through {@link AuditDetailContext} just before returning.
 */
@Service
@RequiredArgsConstructor
public class ClusterJobService {

    private static final String ENTITY_NAME = "ClusterJob";

    private final ClusterNodeRepository clusterNodeRepository;
    private final ClusterTaskRepository clusterTaskRepository;
    private final ClusterJobRepository clusterJobRepository;

    /**
     * Lists all jobs assigned to a node, ordered by priority ascending.
     *
     * @param nodeId the node identifier
     * @return the jobs assigned to the node as DTOs, ordered by priority
     * @throws EntityNotFoundException if no node exists with the given id
     */
    @Transactional(readOnly = true)
    public List<ClusterJobDTO> findByNode(Long nodeId) {
        requireNode(nodeId);
        return clusterJobRepository.findByClusterNodeIdOrderByPriorityAsc(nodeId).stream()
                .map(this::toDTO)
                .toList();
    }

    /**
     * Assigns a task to a node, creating a new ClusterJob.
     * <p>
     * The {@code clusterNodeId} of the body is ignored; the node is always taken from
     * the path. The {@code clusterTaskId} is required and the task must exist. If the
     * job already exists a {@link DuplicateEntityException} is raised. {@code priority}
     * is required and must be {@code >= 0}; {@code enabled} is required.
     *
     * @param nodeId the node identifier (from path)
     * @param dto    the job data
     * @return the created job as a DTO
     * @throws EntityNotFoundException  if the node or task does not exist
     * @throws ValidationException      if clusterTaskId is null, priority is null or negative, or enabled is null
     * @throws DuplicateEntityException if the job already exists
     */
    @Transactional
    @Auditable(operationType = OperationType.CREATE, section = AuditSection.CLUSTER, entityName = ENTITY_NAME)
    public ClusterJobDTO assignJob(Long nodeId, ClusterJobDTO dto) {
        ClusterNode node = requireNode(nodeId);

        Long taskId = dto.clusterTaskId();
        if (taskId == null) {
            throw new ValidationException("clusterTaskId is required");
        }
        validatePriority(dto.priority());
        validateEnabled(dto.enabled());

        ClusterTask task = clusterTaskRepository.findById(taskId)
                .orElseThrow(() -> new EntityNotFoundException("ClusterTask", taskId));

        if (clusterJobRepository.existsById(new ClusterJobPK(nodeId, taskId))) {
            throw new DuplicateEntityException(ENTITY_NAME, "taskId", taskId);
        }

        ClusterJob job = new ClusterJob();
        job.setId(new ClusterJobPK(nodeId, taskId));
        job.setClusterNode(node);
        job.setClusterTask(task);
        job.setPriority(dto.priority());
        job.setEnabled(dto.enabled());

        ClusterJob saved = clusterJobRepository.save(job);

        publishAudit(nodeId, taskId,
                "Assigned task " + taskId + " to node " + nodeId
                        + " (priority=" + saved.getPriority() + ", enabled=" + saved.getEnabled() + ")");

        return toDTO(saved);
    }

    /**
     * Updates an existing job (priority and/or enabled flag) for a node.
     * <p>
     * The {@code clusterNodeId} of the body is ignored. The {@code clusterTaskId}, if
     * present, must match the path {@code taskId}. {@code priority} is required and must
     * be {@code >= 0}; {@code enabled} is required.
     *
     * @param nodeId the node identifier (from path)
     * @param taskId the task identifier (from path)
     * @param dto    the job data
     * @return the updated job as a DTO
     * @throws EntityNotFoundException if the node or job does not exist
     * @throws ValidationException     if clusterTaskId mismatches, priority is null or negative, or enabled is null
     */
    @Transactional
    @Auditable(operationType = OperationType.UPDATE, section = AuditSection.CLUSTER, entityName = ENTITY_NAME)
    public ClusterJobDTO update(Long nodeId, Long taskId, ClusterJobDTO dto) {
        requireNode(nodeId);

        if (dto.clusterTaskId() != null && !dto.clusterTaskId().equals(taskId)) {
            throw new ValidationException("clusterTaskId does not match path task id");
        }
        validatePriority(dto.priority());
        validateEnabled(dto.enabled());

        ClusterJob job = clusterJobRepository.findById(new ClusterJobPK(nodeId, taskId))
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, nodeId + ":" + taskId));

        job.setPriority(dto.priority());
        job.setEnabled(dto.enabled());

        ClusterJob saved = clusterJobRepository.save(job);

        publishAudit(nodeId, taskId,
                "Updated job " + nodeId + ":" + taskId
                        + " (priority=" + saved.getPriority() + ", enabled=" + saved.getEnabled() + ")");

        return toDTO(saved);
    }

    /**
     * Removes a job (task assignment) from a node.
     *
     * @param nodeId the node identifier (from path)
     * @param taskId the task identifier (from path)
     * @throws EntityNotFoundException if the job does not exist
     */
    @Transactional
    @Auditable(operationType = OperationType.DELETE, section = AuditSection.CLUSTER, entityName = ENTITY_NAME)
    public void delete(Long nodeId, Long taskId) {
        ClusterJobPK pk = new ClusterJobPK(nodeId, taskId);
        ClusterJob job = clusterJobRepository.findById(pk)
                .orElseThrow(() -> new EntityNotFoundException(ENTITY_NAME, nodeId + ":" + taskId));

        clusterJobRepository.delete(job);

        publishAudit(nodeId, taskId, "Deleted job " + nodeId + ":" + taskId);
    }

    // =====================================================================
    // Private helpers
    // =====================================================================

    private ClusterNode requireNode(Long nodeId) {
        return clusterNodeRepository.findById(nodeId)
                .orElseThrow(() -> new EntityNotFoundException("ClusterNode", nodeId));
    }

    private void validatePriority(Integer priority) {
        if (priority == null) {
            throw new ValidationException("priority is required");
        }
        if (priority < 0) {
            throw new ValidationException("priority must be greater than or equal to 0");
        }
    }

    private void validateEnabled(Boolean enabled) {
        if (enabled == null) {
            throw new ValidationException("enabled is required");
        }
    }

    private void publishAudit(Long nodeId, Long taskId, String detail) {
        AuditDetailContext.setEntityId(nodeId + ":" + taskId);
        AuditDetailContext.set(detail);
    }

    private ClusterJobDTO toDTO(ClusterJob job) {
        return new ClusterJobDTO(
                job.getId().getClusterNodeId(),
                job.getId().getClusterTaskId(),
                job.getPriority(),
                job.getEnabled()
        );
    }
}
