package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobAudit;
import nl.saxion.e6.recondition.repository.JobAuditDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobAuditServiceTest {
  @Mock SecurityIdentity identity;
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
    verifyNoInteractions(auditDao, authorization);
  }

  @Test
  void retriesAreAcceptedOnlyForIdenticalActorAndPayload() {
    when(identity.isWorker()).thenReturn(true);
    var token = mock(JsonWebToken.class);
    when(identity.getToken()).thenReturn(token);
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getSubject()).thenReturn("worker");
    var job = mock(Job.class);
    when(authorization.job("job", false)).thenReturn(job);
    when(job.getOrganizationId()).thenReturn(10L);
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
  void missingJobIsNotWritten() {
    when(identity.isWorker()).thenReturn(true);
    var token = mock(JsonWebToken.class);
    when(identity.getToken()).thenReturn(token);
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getSubject()).thenReturn("worker");
    when(authorization.job("missing", false)).thenThrow(new NotFoundException());
    assertThrows(NotFoundException.class, () -> service.append("missing",
        new JobAuditService.EventInput("event", "STEP", "detail")));
    verifyNoInteractions(auditDao);
  }

  @Test
  void readAuthorizationPrecedesDatabaseAccess() {
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("job", false);
    assertThrows(ForbiddenException.class, () -> service.list("job"));
    verifyNoInteractions(auditDao);
  }
}
