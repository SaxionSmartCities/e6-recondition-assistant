package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ClientErrorException;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LegacyWorkflowGuardTest {
  @Mock JobDao jobs;
  @InjectMocks JobAuthorization guard;

  @Test void persistedRuntimeIsConflictAndLegacyIsAllowed() {
    var job = mock(Job.class);
    var id = UUID.randomUUID();
    when(job.getId()).thenReturn(id);
    when(jobs.hasWorkflowRuntime(id)).thenReturn(false, true);
    assertDoesNotThrow(() -> guard.requireLegacyJob(job));
    assertEquals(409, assertThrows(ClientErrorException.class, () -> guard.requireLegacyJob(job)).getResponse().getStatus());
  }

  @Test void jobMutationsGuardAfterLockBeforeOtherWork() throws Exception {
    var auth = mock(JobAuthorization.class);
    var job = mock(Job.class);
    when(auth.job("job", true)).thenReturn(job);
    doThrow(new ClientErrorException(409)).when(auth).requireLegacyJob(job);
    var service = new JobService();
    var field = JobService.class.getDeclaredField("authorization");
    field.setAccessible(true);
    field.set(service, auth);
    assertThrows(ClientErrorException.class, () -> service.submitStepAction("job", "key", null));
    assertThrows(ClientErrorException.class, () -> service.changeHold("job", "key", 1L, "reason", false));
    assertThrows(ClientErrorException.class, () -> service.changeHold("job", "key", 1L, "reason", true));
    assertThrows(ClientErrorException.class, () -> service.resolveEscalation("job", null));
    verify(auth, times(4)).job("job", true);
    verify(auth, times(4)).requireLegacyJob(job);
    verifyNoInteractions(job);
  }

  @Test void childWritesGuardTheLockedJob() {
    var auth = mock(JobAuthorization.class);
    var job = mock(Job.class);
    var user = new User();
    when(auth.authorizeJob("job", false)).thenReturn(user);
    when(auth.job("job", true)).thenReturn(job);
    doThrow(new ClientErrorException(409)).when(auth).requireLegacyJob(job);
    var evidence = new JobEvidenceService();
    evidence.authorization = auth;
    assertThrows(ClientErrorException.class, () -> evidence.upload("job", UUID.randomUUID().toString(), "image/jpeg", new byte[] {(byte) 255, (byte) 216, (byte) 255}));
    var identity = mock(SecurityIdentity.class);
    var token = mock(JsonWebToken.class);
    when(identity.isWorker()).thenReturn(true);
    when(identity.getToken()).thenReturn(token);
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getSubject()).thenReturn("subject");
    var audit = new JobAuditService();
    try {
      var authField = JobAuditService.class.getDeclaredField("authorization");
      authField.setAccessible(true);
      authField.set(audit, auth);
      var identityField = JobAuditService.class.getDeclaredField("identity");
      identityField.setAccessible(true);
      identityField.set(audit, identity);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
    assertThrows(ClientErrorException.class, () -> audit.append("job", new JobAuditService.EventInput("id", "type", "detail")));
    verify(auth, times(2)).job("job", true);
    verify(auth, times(2)).requireLegacyJob(job);
  }
}