package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import nl.saxion.e6.reconditioner.workflow.JobStatusInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobServiceStatusTest {
  @Mock private JobAuthorization authorization;
  @InjectMocks private JobService service;

  @Test
  void returnsAtomicSnapshotAfterAuthorization() throws Exception {
    var config = JobServiceSnapshotTest.configuration();
    var state = ReconditionerTransitions.start("job", config);
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    when(job.getCursor()).thenReturn(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(state));
    when(authorization.job("job", false)).thenReturn(job);
    assertEquals(new JobStatusInfo("job", state.status(), state.action().stepKey(), state.completed(), null), service.getJobStatusInfo("job"));
    var order = inOrder(authorization, job);
    order.verify(authorization).authorizeJob("job", false);
    order.verify(authorization).job("job", false);
    order.verify(job).getCursor();
  }

  @Test
  void deniedAccessDoesNotQueryWorkflow() {
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("job", false);
    assertThrows(ForbiddenException.class, () -> service.getJobStatusInfo("job"));
    verify(authorization, never()).job(anyString(), anyBoolean());
  }
}