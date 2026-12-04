package org.myorganization.template.cluster;

/**
 * Interface defining the lock operations required by the HeartbeatWorker.
 * <p>
 * The concrete implementation is {@code ClusterLockService}, in the same module.
 */
public interface HeartbeatLockService {

    /**
     * Acquires a lock identified by resource name, blocking until available.
     *
     * @param resourceName the name of the resource to lock
     */
    void acquireLock(String resourceName);

    /**
     * Releases a lock identified by resource name and updates metrics.
     *
     * @param resourceName the name of the resource to unlock
     */
    void releaseLock(String resourceName);
}
