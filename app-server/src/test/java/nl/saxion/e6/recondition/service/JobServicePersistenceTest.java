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
    set(service, "configurationService", configurations);
    UUID id = UUID.randomUUID();
    var typedConfig = JobServiceSnapshotTest.configuration();
    var initial = ReconditionerTransitions.start(id.toString(), typedConfig);
    var job = new Job(id, 1, 2, 3, 4, initial.status().name(), OffsetDateTime.now());
    job.setCursor(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(initial));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(JobServiceSnapshotTest.payload());
    doAnswer(invocation -> {
      var step = invocation.getArgument(0);
      Field field = step.getClass().getDeclaredField("id");
      field.setAccessible(true);
      field.set(step, 10L);
      return null;
    }).when(history).saveStep(any());
    var submission = new StepSubmission("inspection", 999L, Map.of("check", true), null, null, 1L);
    var result = service.submitStepAction(id.toString(), "key", submission);
    assertEquals(JobStatus.COMPLETED, result.status());
    assertEquals("COMPLETED", job.getStatus());
    verify(history).appendAttempt(any());
    var captured = org.mockito.ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult.class);
    verify(history).saveResult(captured.capture());
    when(history.result(id, "key")).thenReturn(Optional.of(captured.getValue()));
    assertEquals(result, service.submitStepAction(id.toString(), "key", submission));
    assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> service.submitStepAction(id.toString(), "key",
        new StepSubmission("inspection", 3L, Map.of("check", false), null, null, 1L)));
    verify(configurations, times(1)).getConfigurationPayloadById(4L);
    verify(history, times(1)).appendAttempt(any());
    verify(audit, times(1)).appendHuman(eq(job), eq(user), eq("STEP_SUBMITTED"), anyString());
  }

  @Test
  void submissionReadsPinnedSnapshotOnlyAfterAuthorizationAndReplayCheck() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "configurationService", configurations);
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var payload = new nl.saxion.e6.recondition.domain.entity.ConfigurationPayload();
    payload.setPayload("{}");
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(payload);
    var submission = new StepSubmission("inspection", 3L, Map.of(), null, null, 1L);
    assertEquals(422, assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.submitStepAction(id.toString(), "key", submission)).getResponse().getStatus());
    var order = inOrder(authorization, history, configurations);
    order.verify(authorization).authorizeOwner(user, job);
    order.verify(history).result(id, "key");
    order.verify(configurations).getConfigurationPayloadById(4L);
    verify(history, never()).saveStep(any());
  }

  @Test
  void mutationRequiresConfigWhenThereIsNoReplay() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var evidence = mock(JobEvidenceService.class);
    var configurations = mock(ConfigurationService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "evidenceService", evidence);
    set(service, "configurationService", configurations);
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    job.setCursor(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
        ReconditionerTransitions.start(id.toString(), JobServiceSnapshotTest.configuration())));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var submission = new StepSubmission("inspection", 3L, Map.of("check", true), null, null, 1L);
    var payload = JobServiceSnapshotTest.payload();
    payload.setPayload("{}");
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(payload);
    assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.submitStepAction(id.toString(), "key", submission));
    verify(history, never()).saveStep(any());
    verify(history, never()).saveResult(any());
  }

  @Test
  void escalationAuthorizesAndLoadsPinnedSnapshotBeforeTransition() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "configurationService", configurations);
    var user = new User();
    user.setId(3L);
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "AWAITING_SUPERVISOR", OffsetDateTime.now());
    when(authorization.access(true)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var resolution = new EscalationResolution(3L, "RETRY_STEP", "reviewed");
    var payload = JobServiceSnapshotTest.payload();
    payload.setPayload("{}");
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(payload);
    assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.resolveEscalation(id.toString(), resolution));
    var order = inOrder(authorization, configurations);
    order.verify(authorization).authorizeOwner(user, job);
    order.verify(configurations).getConfigurationPayloadById(4L);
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
    when(authorization.job(id.toString(), true)).thenReturn(job);
    doThrow(new jakarta.ws.rs.ForbiddenException()).when(authorization).authorizeOwner(user, job);
    var submission = new StepSubmission("inspection", 3L, Map.of(), null, null, 1L);
    assertThrows(jakarta.ws.rs.ForbiddenException.class,
        () -> service.submitStepAction(id.toString(), "key", submission));
    verifyNoInteractions(history);
  }

  private static void set(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}