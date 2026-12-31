package org.myorganization.template.webapp.worker;

import org.myorganization.template.cluster.AbstractClusterWorker;
import org.myorganization.template.cluster.service.ClusterWorkerPortsService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * TEMPORARY background worker (communication) governed by the cluster.
 * <p>
 * Requires a CLUSTER_TASK named {@value #TASK_NAME} with an enabled CLUSTER_JOB
 * for the current node; otherwise the governance checks abort the execution.
 */
@Slf4j
@Component
public class CommunicationWorker extends AbstractClusterWorker {

    static final String TASK_NAME = "COMMUNICATIONS";

    public CommunicationWorker(ClusterWorkerPortsService ports) {
        super(ports, ports, ports);
    }

    @Override
    @Scheduled(fixedDelayString = "${template.cluster.workers.interval:60000}")
    public void execute() {
        super.execute();
    }

    @Override
    protected String getTaskName() {
        return TASK_NAME;
    }

    @Override
    protected void handleExecute() {
        log.info("CommunicationWorker executing (temporary placeholder).");
    }
}

