package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobHistoryDao;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.workflow.EscalationResolution;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import org.junit.jupiter.api.Test;

class JobServicePersistenceTest {
  @Test
  void submissionPersistsAndReplaysOriginalResponse() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    var evidence = mock(JobEvidenceService.class);
    var audit = mock(JobAuditService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "evidenceService", evidence);
    set(service, "audit", audit);
    UUID id = UUID.randomUUID();
    var typedConfig = JobServiceSnapshotTest.configuration();
    var initial = ReconditionerTransitions.start(id.toString(), typedConfig);
    var job = new Job(id, 1, 2, 3, 4, initial.status().name(), OffsetDateTime.now());
    job.setCursor(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(initial));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    when(authorization.job(id.toString(), false)).thenReturn(job);
    doAnswer(invocation -> {
      var step = invocation.getArgument(0);
      Field field = step.getClass().getDeclaredField("id");
      field.setAccessible(true);
      field.set(step, 10L);
      return null;
    }).when(history).saveStep(any());
    var submission = new StepSubmission("inspection", 999L, Map.of("check", true), null, null, 1L);
    assertEquals(4L, service.getPinnedConfigurationPayloadId(id.toString(), false));
    assertTrue(service.findStepActionReplay(id.toString(), "key", submission).isEmpty());
    assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.submitStepAction(id.toString(), "key", submission, 5L, typedConfig));
    verifyNoInteractions(evidence);
    var result = service.submitStepAction(id.toString(), "key", submission, 4L, typedConfig);
    assertEquals(JobStatus.COMPLETED, result.status());
    assertEquals("COMPLETED", job.getStatus());
    verify(history).appendAttempt(any());
    var captured = org.mockito.ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult.class);
    verify(history).saveResult(captured.capture());
    when(history.result(id, "key")).thenReturn(Optional.of(captured.getValue()));
    assertEquals(Optional.of(result), service.findStepActionReplay(id.toString(), "key", submission));
    assertEquals(result, service.submitStepAction(id.toString(), "key", submission, 4L, null));
    assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.submitStepAction(id.toString(), "key", submission, 5L, typedConfig));
    assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> service.findStepActionReplay(id.toString(), "key",
        new StepSubmission("inspection", 3L, Map.of("check", false), null, null, 1L)));
    assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> service.submitStepAction(id.toString(), "key",
        new StepSubmission("inspection", 3L, Map.of("check", false), null, null, 1L), 4L, typedConfig));
    verifyNoInteractions(configurations);
    verify(history, times(1)).appendAttempt(any());
    verify(audit, times(1)).appendHuman(eq(job), eq(user), eq("STEP_SUBMITTED"), anyString());
  }

  @Test
  void mutationRequiresConfigWhenThereIsNoReplay() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var evidence = mock(JobEvidenceService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "evidenceService", evidence);
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    job.setCursor(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
        ReconditionerTransitions.start(id.toString(), JobServiceSnapshotTest.configuration())));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var submission = new StepSubmission("inspection", 3L, Map.of("check", true), null, null, 1L);
    assertThrows(jakarta.ws.rs.BadRequestException.class,
        () -> service.submitStepAction(id.toString(), "key", submission, 4L, null));
    verify(history, never()).saveStep(any());
    verify(history, never()).saveResult(any());
  }

  @Test
  void escalationReauthorizesAndRejectsMismatchedSnapshotBeforeTransition() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    var user = new User();
    user.setId(3L);
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "AWAITING_SUPERVISOR", OffsetDateTime.now());
    when(authorization.access(true)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var resolution = new EscalationResolution(3L, "RETRY_STEP", "reviewed");
    assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.resolveEscalation(id.toString(), resolution, 5L, null));
    verify(authorization).authorizeOwner(user, job);
    verifyNoInteractions(history);
  }

  @Test
  void unauthorizedLookupsNeverExposeSnapshotOrReplay() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    var user = new User();
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), false)).thenReturn(job);
    doThrow(new jakarta.ws.rs.ForbiddenException()).when(authorization).authorizeOwner(user, job);
    var submission = new StepSubmission("inspection", 3L, Map.of(), null, null, 1L);
    assertThrows(jakarta.ws.rs.ForbiddenException.class,
        () -> service.getPinnedConfigurationPayloadId(id.toString(), false));
    assertThrows(jakarta.ws.rs.ForbiddenException.class,
        () -> service.findStepActionReplay(id.toString(), "key", submission));
    verifyNoInteractions(history);
  }

  private static void set(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}