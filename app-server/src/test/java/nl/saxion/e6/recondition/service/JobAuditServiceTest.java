package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionDescription;
import io.temporal.client.WorkflowStub;
import io.temporal.common.SearchAttributes;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.domain.JobAudit;
import nl.saxion.e6.recondition.repository.JobAuditDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.reconditioner.workflow.JobSearchAttributes;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobAuditServiceTest {
  @Mock SecurityIdentity identity;
  @Mock WorkflowClient client;
  @Mock JobAuthorization authorization;
  @Mock JobAuditDao auditDao;
  @InjectMocks JobAuditService service;

  @Test
  void rejectsUntrustedWorkerAndMissingSubjectBeforeWriting() {
    var event = new JobAuditService.EventInput("event", "STEP", "detail");
    assertThrows(ForbiddenException.class, () -> service.append("job", event));
    when(identity.isWorker()).thenReturn(true);
    var token = mock(JsonWebToken.class);
    when(identity.getToken()).thenReturn(token);
    when(token.getIssuer()).thenReturn("issuer");
    assertThrows(ForbiddenException.class, () -> service.append("job", event));
    verifyNoInteractions(auditDao, client);
  }

  @Test
  void retriesAreAcceptedOnlyForIdenticalActorAndPayload() {
    when(identity.isWorker()).thenReturn(true);
    var token = mock(JsonWebToken.class);
    when(identity.getToken()).thenReturn(token);
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getSubject()).thenReturn("worker");
    var stub = mock(WorkflowStub.class);
    var description = mock(WorkflowExecutionDescription.class);
    when(client.newUntypedWorkflowStub("job")).thenReturn(stub);
    when(stub.describe()).thenReturn(description);
    when(description.getWorkflowType()).thenReturn("ReconditionerWorkflow");
    when(description.getTypedSearchAttributes()).thenReturn(SearchAttributes.newBuilder()
        .set(JobSearchAttributes.ORGANIZATION_ID, 10L).build());
    when(auditDao.insertIfAbsent(any())).thenReturn(true, false, false);
    when(auditDao.matches(any())).thenReturn(true, false);
    var event = new JobAuditService.EventInput("event", "STEP", "detail");
    assertDoesNotThrow(() -> service.append("job", event));
    assertDoesNotThrow(() -> service.append("job", event));
    assertThrows(ClientErrorException.class, () -> service.append("job", event));
    verify(auditDao, times(3)).insertIfAbsent(argThat((JobAudit audit) ->
        audit.getActorSubject().equals("worker") && audit.getOrganizationId() == 10L
            && audit.getId().jobId().equals("job") && audit.getId().eventId().equals("event")));
  }

  @Test
  void readAuthorizationPrecedesDatabaseAccess() {
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("job", false);
    assertThrows(ForbiddenException.class, () -> service.list("job"));
    verifyNoInteractions(auditDao);
  }
}
