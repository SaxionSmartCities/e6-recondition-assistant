package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import io.temporal.client.WorkflowClient;
import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import nl.saxion.e6.reconditioner.workflow.JobStatusInfo;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobServiceStatusTest {
  @Mock private WorkflowClient client;
  @Mock private JobAuthorization authorization;
  @Mock private ReconditionerWorkflow workflow;
  @InjectMocks private JobService service;

  @Test
  void returnsAtomicSnapshotAfterAuthorization() {
    var snapshot = new JobStatusInfo("job", JobStatus.IN_PROGRESS, "step", 4, null);
    when(client.newWorkflowStub(ReconditionerWorkflow.class, "job")).thenReturn(workflow);
    when(workflow.getStatusInfo()).thenReturn(snapshot);

    assertSame(snapshot, service.getJobStatusInfo("job"));
    var order = inOrder(authorization, client, workflow);
    order.verify(authorization).authorizeJob("job", false);
    order.verify(client).newWorkflowStub(ReconditionerWorkflow.class, "job");
    order.verify(workflow).getStatusInfo();
    verifyNoMoreInteractions(workflow);
  }

  @Test
  void deniedAccessDoesNotQueryWorkflow() {
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("job", false);
    assertThrows(ForbiddenException.class, () -> service.getJobStatusInfo("job"));
    verifyNoInteractions(client, workflow);
  }
}