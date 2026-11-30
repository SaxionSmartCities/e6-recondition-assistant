package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.NotFoundException;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobServiceEvidenceTest {
  @Mock JobAuthorization authorization;
  @Mock JobEvidenceService evidence;
  @Mock nl.saxion.e6.recondition.repository.JobHistoryDao history;
  @Mock ConfigurationService configurations;
  @InjectMocks JobService service;

  @Test void invalidEvidenceNeverPersistsAnAttempt() throws Exception {
    User user = new User();
    user.setId(7L);
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job("job", true)).thenReturn(job);
    when(configurations.getConfigurationPayloadById(0L)).thenReturn(JobServiceSnapshotTest.payload());
    var refs = List.of("d97f7e65-e766-457a-b955-fc3b919143ae");
    doThrow(new NotFoundException()).when(evidence).validateReferences("job", refs);
    var submission = new StepSubmission("step", 99L, Map.of(), refs, null, 1L);
    assertThrows(NotFoundException.class, () -> service.submitStepAction("job", "key", submission));
    var order = inOrder(authorization, evidence);
    order.verify(authorization).access(false);
    order.verify(authorization).job("job", true);
    order.verify(authorization).authorizeOwner(user, job);
    order.verify(evidence).validateReferences("job", refs);
    verify(history, never()).appendAttempt(any());
  }

  @Test void validEvidenceIsCheckedBeforeReadingState() throws Exception {
    User user = new User();
    user.setId(7L);
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job("job", true)).thenReturn(job);
    when(configurations.getConfigurationPayloadById(0L)).thenReturn(JobServiceSnapshotTest.payload());
    var refs = List.of("d97f7e65-e766-457a-b955-fc3b919143ae");
    when(job.getCursor()).thenThrow(new IllegalStateException("stop"));
    var submission = new StepSubmission("step", 99L, Map.of(), refs, null, 1L);
    assertThrows(IllegalStateException.class, () -> service.submitStepAction("job", "key", submission));
    var order = inOrder(authorization, evidence, job);
    order.verify(authorization).access(false);
    order.verify(authorization).job("job", true);
    order.verify(authorization).authorizeOwner(user, job);
    order.verify(evidence).validateReferences("job", refs);
    order.verify(job).getCursor();
  }
}
