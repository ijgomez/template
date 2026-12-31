package org.myorganization.template.cluster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.myorganization.template.cluster.AbstractClusterWorker.ClusterWorkerAuditPort;
import org.myorganization.template.cluster.AbstractClusterWorker.ClusterWorkerLockPort;
import org.myorganization.template.cluster.AbstractClusterWorker.ClusterWorkerTaskPort;
import org.myorganization.template.cluster.AbstractClusterWorker.TaskInfo;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the audit recording of skipped runs in {@link AbstractClusterWorker}.
 */
@ExtendWith(MockitoExtension.class)
class AbstractClusterWorkerAuditTest {

    private static final String TASK_NAME = "TEST_TASK";

    @Mock
    private ClusterWorkerTaskPort taskPort;
    @Mock
    private ClusterWorkerLockPort lockPort;
    @Mock
    private ClusterWorkerAuditPort auditPort;

    private AbstractClusterWorker worker;

    @BeforeEach
    void setUp() {
        worker = new AbstractClusterWorker(taskPort, lockPort, auditPort) {
            @Override
            protected String getTaskName() {
                return TASK_NAME;
            }

            @Override
            protected void handleExecute() {
                // no-op
            }
        };
    }

    @Test
    void execute_shouldRecordWarning_whenClusterTaskNotFound() {
        // given
        when(taskPort.findTaskByName(TASK_NAME)).thenReturn(null);

        // when
        worker.execute();

        // then
        verify(auditPort).recordWarning(TASK_NAME, "audit.cluster.worker.taskNotFound", TASK_NAME);
    }

    @Test
    void execute_shouldRecordWarningOnce_whenSameReasonRepeats() {
        // given
        when(taskPort.findTaskByName(TASK_NAME)).thenReturn(null);

        // when
        worker.execute();
        worker.execute();

        // then
        verify(auditPort, times(1)).recordWarning(eq(TASK_NAME), eq("audit.cluster.worker.taskNotFound"), eq(TASK_NAME));
    }

    @Test
    void execute_shouldRecordWarning_whenNotEnoughAliveNodes() {
        // given
        when(taskPort.findTaskByName(TASK_NAME)).thenReturn(new TaskInfo(1L, TASK_NAME, 1, 3));
        when(taskPort.getCurrentNodeId()).thenReturn(10L);
        when(taskPort.findJobForNodeAndTask(10L, 1L))
                .thenReturn(new AbstractClusterWorker.JobInfo(10L, 1L, 1, true));
        when(taskPort.countAliveNodes()).thenReturn(1L);

        // when
        worker.execute();

        // then
        verify(auditPort).recordWarning(TASK_NAME, "audit.cluster.worker.notEnoughNodes", 1L, TASK_NAME, 3);
    }

    @Test
    void execute_shouldNotFail_whenAuditPortThrows() {
        // given
        when(taskPort.findTaskByName(TASK_NAME)).thenReturn(null);
        doThrow(new IllegalStateException("db down")).when(auditPort)
                .recordWarning(anyString(), anyString(), eq(TASK_NAME));

        // when
        worker.execute();

        // then
        verify(auditPort).recordWarning(eq(TASK_NAME), anyString(), eq(TASK_NAME));
        verifyNoInteractions(lockPort);
    }
}
