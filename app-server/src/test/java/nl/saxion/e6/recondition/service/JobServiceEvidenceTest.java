package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import io.temporal.client.WorkflowClient;
import jakarta.ws.rs.NotFoundException;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.reconditioner.workflow.StepSubmission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobServiceEvidenceTest {
  @Mock JobAuthorization authorization;
  @Mock JobEvidenceService evidence;
  @Mock WorkflowClient client;
  @InjectMocks JobService service;

  @Test void invalidEvidenceNeverStartsTemporalUpdate() {
    User user = new User();
    user.setId(7L);
    when(authorization.authorizeJob("job", false)).thenReturn(user);
    var refs = List.of("d97f7e65-e766-457a-b955-fc3b919143ae");
    doThrow(new NotFoundException()).when(evidence).validateReferences("job", refs);
    var submission = new StepSubmission("step", 99L, Map.of(), refs, null, 1L);
    assertThrows(NotFoundException.class, () -> service.submitStepAction("job", "key", submission));
    var order = inOrder(authorization, evidence);
    order.verify(authorization).authorizeJob("job", false);
    order.verify(evidence).validateReferences("job", refs);
    verifyNoInteractions(client);
  }

  @Test void validEvidenceIsCheckedBeforeObtainingUpdateStub() {
    User user = new User();
    user.setId(7L);
    when(authorization.authorizeJob("job", false)).thenReturn(user);
    var refs = List.of("d97f7e65-e766-457a-b955-fc3b919143ae");
    when(client.newUntypedWorkflowStub("job")).thenThrow(new IllegalStateException("stop"));
    var submission = new StepSubmission("step", 99L, Map.of(), refs, null, 1L);
    assertThrows(IllegalStateException.class, () -> service.submitStepAction("job", "key", submission));
    var order = inOrder(authorization, evidence, client);
    order.verify(authorization).authorizeJob("job", false);
    order.verify(evidence).validateReferences("job", refs);
    order.verify(client).newUntypedWorkflowStub("job");
  }
}
