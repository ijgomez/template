package org.myorganization.template.cluster;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.myorganization.template.core.audit.AuditMessages;


/**
 * Abstract base class for cluster-governed tasks.
 * <p>
 * Implements the template method pattern for task execution governance:
 * <ol>
 *   <li>Get task name via {@link #getTaskName()}</li>
 *   <li>Verify ClusterTask exists</li>
 *   <li>Verify ClusterJob is enabled for the current node</li>
 *   <li>Verify ALIVE nodes &ge; minNodes</li>
 *   <li>Calculate if current node should execute based on priority</li>
 *   <li>Acquire lock if nodes &gt; 1</li>
 *   <li>Call {@link #handleExecute()}</li>
 *   <li>Release lock in finally block</li>
 * </ol>
 * <p>
 * Subclasses must implement {@link #handleExecute()} and {@link #getTaskName()},
 * and provide the required port implementations via constructor injection.
 */
@Slf4j
public abstract class AbstractClusterWorker {

    private final ClusterWorkerTaskPort taskPort;
    private final ClusterWorkerLockPort lockPort;
    private final ClusterWorkerAuditPort auditPort;

    /** Last skip reason already recorded in the audit log, to avoid flooding it on every run. */
    private volatile String lastAuditedReason;

    /**
     * Creates a new AbstractClusterWorker with the required ports and no audit recording.
     *
     * @param taskPort port for querying cluster task/job/node information
     * @param lockPort port for acquiring and releasing cluster locks
     */
    protected AbstractClusterWorker(ClusterWorkerTaskPort taskPort, ClusterWorkerLockPort lockPort) {
        this(taskPort, lockPort, null);
    }

    /**
     * Creates a new AbstractClusterWorker that also records in the audit log why a run was skipped.
     *
     * @param taskPort  port for querying cluster task/job/node information
     * @param lockPort  port for acquiring and releasing cluster locks
     * @param auditPort port for recording skip warnings in the audit log (may be null)
     */
    protected AbstractClusterWorker(ClusterWorkerTaskPort taskPort, ClusterWorkerLockPort lockPort,
            ClusterWorkerAuditPort auditPort) {
        this.taskPort = taskPort;
        this.lockPort = lockPort;
        this.auditPort = auditPort;
    }

    /**
     * Template method that orchestrates the cluster task execution governance flow.
     * <p>
     * Verifies all preconditions before executing, acquires a lock if multiple nodes
     * can execute the task concurrently, and releases it in a finally block.
     */
    public void execute() {
        String taskName = getTaskName();

        // 1. Verify ClusterTask exists
        TaskInfo taskInfo = taskPort.findTaskByName(taskName);
        if (taskInfo == null) {
            skip(taskName, "audit.cluster.worker.taskNotFound", taskName);
            return;
        }

        // 2. Verify ClusterJob enabled for current node
        Long currentNodeId = taskPort.getCurrentNodeId();
        if (currentNodeId == null) {
            skip(taskName, "audit.cluster.worker.nodeNotRegistered", taskName);
            return;
        }

        JobInfo jobInfo = taskPort.findJobForNodeAndTask(currentNodeId, taskInfo.taskId());
        if (jobInfo == null || !jobInfo.enabled()) {
            skip(taskName, "audit.cluster.worker.noEnabledJob", currentNodeId, taskName);
            return;
        }

        // 3. Verify ALIVE nodes >= minNodes
        long aliveCount = taskPort.countAliveNodes();
        if (aliveCount < taskInfo.minNodes()) {
            skip(taskName, "audit.cluster.worker.notEnoughNodes", aliveCount, taskName, taskInfo.minNodes());
            return;
        }

        // 4. Calculate if current node should execute (based on priority and task.nodes)
        if (!shouldCurrentNodeExecute(taskInfo, currentNodeId)) {
            // Normal in multi-node setups (another node runs the task): debug only, not audited.
            log.debug("Node {} is not among the top {} priority candidates for task '{}'. Aborting.",
                    currentNodeId, taskInfo.nodes(), taskName);
            return;
        }

        // The task is going to run: forget the last skip reason so a future skip is reported again
        lastAuditedReason = null;

        // 5. Acquire lock if nodes > 1
        boolean lockAcquired = false;
        if (taskInfo.nodes() > 1) {
            lockPort.acquireLock(taskName);
            lockAcquired = true;
        }

        try {
            // 6. Execute the task
            handleExecute();
        } finally {
            // 7. Release lock if acquired
            if (lockAcquired) {
                lockPort.releaseLock(taskName);
            }
        }
    }

    /**
     * Logs why the task is not being executed and records the reason in the audit log.
     * <p>
     * The log line is the final English text of the message. The audit log stores the key and its
     * arguments, so each reader sees the text in their own language. An identical reason is
     * recorded only once until the task runs again, so the periodic scheduler does not flood the
     * audit table.
     *
     * @param taskName   the task name
     * @param messageKey key of the message in {@code audit/messages}
     * @param args       message arguments
     */
    private void skip(String taskName, String messageKey, Object... args) {
        String reason = AuditMessages.english(messageKey, args);
        log.warn("{}", reason);
        if (auditPort != null && !reason.equals(lastAuditedReason)) {
            lastAuditedReason = reason;
            try {
                auditPort.recordWarning(taskName, messageKey, args);
            } catch (RuntimeException e) {
                log.warn("Could not record audit warning for task '{}': {}", taskName, e.getMessage());
            }
        }
    }

    /**
     * Determines if the current node should execute the task based on priority ranking.
     * <p>
     * Gets all enabled jobs for the task ordered by priority (ascending), filters to only
     * those whose node is ALIVE, and checks if the current node is within the top N candidates
     * where N = task.nodes.
     *
     * @param taskInfo      the task configuration
     * @param currentNodeId the current node's identifier
     * @return true if the current node should execute
     */
    private boolean shouldCurrentNodeExecute(TaskInfo taskInfo, Long currentNodeId) {
        List<CandidateInfo> candidates = taskPort.findEnabledCandidatesForTask(taskInfo.taskId());

        int maxExecutors = taskInfo.nodes();
        int aliveCount = 0;
        for (CandidateInfo candidate : candidates) {
            if (candidate.nodeAlive()) {
                if (candidate.nodeId().equals(currentNodeId)) {
                    return true;
                }
                aliveCount++;
                if (aliveCount >= maxExecutors) {
                    break;
                }
            }
        }

        return false;
    }

    /**
     * Returns the name of the cluster task this worker handles.
     * Must match a name registered in the CLUSTER_TASK table.
     *
     * @return the task name
     */
    protected abstract String getTaskName();

    /**
     * Contains the actual business logic of the cluster task.
     * Called only after all governance checks pass.
     */
    protected abstract void handleExecute();

    // =====================================================================
    // Port interfaces (dependency inversion for module isolation)
    // =====================================================================

    /**
     * Port interface for querying cluster task, job, and node information.
     * Implemented by the core module's service layer.
     */
    public interface ClusterWorkerTaskPort {

        /**
         * Finds a cluster task by its unique name.
         *
         * @param name the task name
         * @return task info or null if not found
         */
        TaskInfo findTaskByName(String name);

        /**
         * Gets the current node's identifier (based on hostname).
         *
         * @return the current node's ID, or null if not registered
         */
        Long getCurrentNodeId();

        /**
         * Finds the job assignment for a given node and task.
         *
         * @param nodeId the node identifier
         * @param taskId the task identifier
         * @return job info or null if no assignment exists
         */
        JobInfo findJobForNodeAndTask(Long nodeId, Long taskId);

        /**
         * Counts the number of nodes with ALIVE status.
         *
         * @return the count of alive nodes
         */
        long countAliveNodes();

        /**
         * Finds all enabled candidate jobs for a task, ordered by priority (ascending).
         * Each candidate includes whether its node is ALIVE.
         *
         * @param taskId the task identifier
         * @return ordered list of candidates
         */
        List<CandidateInfo> findEnabledCandidatesForTask(Long taskId);
    }

    /**
     * Port interface for cluster lock operations.
     * Implemented by the cluster module's ClusterLockService.
     */
    public interface ClusterWorkerLockPort {

        /**
         * Acquires a lock identified by resource name.
         *
         * @param resourceName the name of the resource/task to lock
         */
        void acquireLock(String resourceName);

        /**
         * Releases a lock identified by resource name.
         *
         * @param resourceName the name of the resource/task to unlock
         */
        void releaseLock(String resourceName);
    }

    /**
     * Port interface for recording worker warnings in the audit log.
     * Implemented by the cluster module on top of the core AuditService.
     */
    public interface ClusterWorkerAuditPort {

        /**
         * Records a warning explaining why a background task is not being executed. The audit log
         * stores the message key and its arguments, not the text.
         *
         * @param taskName   the task name
         * @param messageKey key of the message in {@code audit/messages}
         * @param args       message arguments
         */
        void recordWarning(String taskName, String messageKey, Object... args);
    }

    // =====================================================================
    // Value objects for port communication
    // =====================================================================

    /**
     * Immutable record holding cluster task configuration.
     *
     * @param taskId   the task identifier
     * @param name     the task name
     * @param nodes    max number of nodes that can execute this task simultaneously
     * @param minNodes minimum ALIVE nodes required for execution
     */
    public record TaskInfo(Long taskId, String name, int nodes, int minNodes) {
    }

    /**
     * Immutable record holding job assignment information for a node/task pair.
     *
     * @param nodeId   the node identifier
     * @param taskId   the task identifier
     * @param priority the priority value (lower = higher priority)
     * @param enabled  whether the assignment is active
     */
    public record JobInfo(Long nodeId, Long taskId, int priority, boolean enabled) {
    }

    /**
     * Immutable record holding candidate information for priority calculation.
     *
     * @param nodeId    the node identifier
     * @param priority  the priority value (lower = higher priority)
     * @param nodeAlive whether the node currently has ALIVE status
     */
    public record CandidateInfo(Long nodeId, int priority, boolean nodeAlive) {
    }
}
