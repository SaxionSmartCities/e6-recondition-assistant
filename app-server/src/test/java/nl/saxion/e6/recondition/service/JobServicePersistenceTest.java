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
  void holdRequiresActiveAuthorizedOrganizationMember() throws Exception {
    var service = new JobService();
    var authorization = new JobAuthorization();
    var identity = mock(nl.saxion.e6.recondition.security.SecurityIdentity.class);
    var jobs = mock(nl.saxion.e6.recondition.repository.JobDao.class);
    var history = mock(JobHistoryDao.class);
    set(authorization, "identity", identity);
    set(authorization, "jobs", jobs);
    set(service, "authorization", authorization);
    set(service, "history", history);
    var user = new User();
    user.setId(3L);
    user.setStatus(nl.saxion.e6.recondition.domain.UserStatusType.ACTIVE);
    user.setRoles(java.util.Set.of("operator"));
    var organization = new nl.saxion.e6.recondition.domain.entity.Organization();
    organization.setId(1L);
    user.setOrganization(organization);
    when(identity.getRealUser()).thenReturn(user);
    var id = UUID.randomUUID();
    when(jobs.lock(id)).thenReturn(Optional.of(new Job(id, 2, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now())));
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> service.changeHold(id.toString(), "key", 1L, null, false));
    user.setRoles(java.util.Set.of());
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> service.changeHold(id.toString(), "key", 1L, null, false));
    verifyNoInteractions(history);
  }
  @Test
  void holdCommandsAreAuthorizedIdempotentAndAudited() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var audit = mock(JobAuditService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "audit", audit);
    var id = UUID.randomUUID();
    var initial = ReconditionerTransitions.start(id.toString(), JobServiceSnapshotTest.configuration());
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    job.setCursor(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(initial));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var paused = service.changeHold(id.toString(), "key", 1L, "break", false);
    assertEquals(JobStatus.ON_HOLD, paused.status());
    assertEquals("ON_HOLD", job.getStatus());
    var captured = org.mockito.ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult.class);
    verify(history).saveResult(captured.capture());
    when(history.result(id, "key")).thenReturn(Optional.of(captured.getValue()));
    assertEquals(paused, service.changeHold(id.toString(), "key", 1L, "break", false));
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.changeHold(id.toString(), "key", 1L, "other", false)).getResponse().getStatus());
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> service.changeHold(id.toString(), "other", 1L, null, true)).getResponse().getStatus());
    var resumed = service.changeHold(id.toString(), "resume", 2L, null, true);
    assertEquals(JobStatus.IN_PROGRESS, resumed.status());
    verify(authorization, times(5)).authorizeOwner(user, job);
    verify(audit).appendHuman(eq(job), eq(user), eq("JOB_PAUSED"), contains("break"));
    verify(audit).appendHuman(eq(job), eq(user), eq("JOB_RESUMED"), anyString());
    verify(history, times(2)).saveResult(any());
  }
  @Test
  void safetyHoldPersistsRewoundProgressAndResumeRechecks() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "evidenceService", mock(JobEvidenceService.class));
    set(service, "audit", mock(JobAuditService.class));
    set(service, "configurationService", configurations);
    var first = new nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig("one", "SAFETY_GATE", "One", "", false, null, null, null);
    var second = new nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig("two", "SAFETY_GATE", "Two", "", false, null, null, null,
        null, false);
    var config = new nl.saxion.e6.recondition.domain.workflow.WorkflowConfig(1L, "1", java.util.List.of(
        new nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig("inspection", "Inspection", "SAFETY_GATE", java.util.List.of(first, second))));
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    job.setCursor(mapper.writeValueAsString(ReconditionerTransitions.start(id.toString(), config)));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var payload = JobServiceSnapshotTest.payload();
    var root = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(payload.getPayload());
    root.set("workflowConfig", mapper.valueToTree(config));
    payload.setPayload(mapper.writeValueAsString(root));
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(payload);
    doAnswer(invocation -> {
      var step = invocation.getArgument(0);
      Field field = step.getClass().getDeclaredField("id");
      field.setAccessible(true);
      field.set(step, 10L);
      return null;
    }).when(history).saveStep(any());
    var next = service.submitStepAction(id.toString(), "first", new StepSubmission("inspection", 3L, Map.of("one", false), null, null, 1L));
    assertEquals(1, mapper.readValue(job.getCursor(), ReconditionerTransitions.State.class).completed());
    var held = service.submitStepAction(id.toString(), "hold", new StepSubmission("inspection", 3L, Map.of("two", true), null, null, next.actionRevision(), false, "HOLD"));
    assertEquals(0, mapper.readValue(job.getCursor(), ReconditionerTransitions.State.class).completed());
    var resumed = service.changeHold(id.toString(), "resume", held.actionRevision(), null, true);
    next = service.submitStepAction(id.toString(), "repeat", new StepSubmission("inspection", 3L, Map.of("one", false), null, null, resumed.actionRevision()));
    service.submitStepAction(id.toString(), "finish", new StepSubmission("inspection", 3L, Map.of("two", false), null, null, next.actionRevision()));
    assertEquals(2, mapper.readValue(job.getCursor(), ReconditionerTransitions.State.class).completed());
    verify(history, times(4)).appendAttempt(any());
  }

  @Test
  void correctionReplayDoesNotDuplicatePersistedAttempt() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "evidenceService", mock(JobEvidenceService.class));
    set(service, "audit", mock(JobAuditService.class));
    set(service, "configurationService", configurations);
    var rule = new nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig("check", "INSPECTION_POINT", "Check", "", false, true, "Fix", null,
        null, false);
    var config = new nl.saxion.e6.recondition.domain.workflow.WorkflowConfig(1L, "1", java.util.List.of(
        new nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig("inspection", "Inspection", "INSPECTION_POINT", java.util.List.of(rule))));
    var id = UUID.randomUUID();
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    job.setCursor(mapper.writeValueAsString(ReconditionerTransitions.start(id.toString(), config)));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var payload = JobServiceSnapshotTest.payload();
    var root = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(payload.getPayload());
    root.set("workflowConfig", mapper.valueToTree(config));
    payload.setPayload(mapper.writeValueAsString(root));
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(payload);
    doAnswer(invocation -> {
      var step = invocation.getArgument(0);
      Field field = step.getClass().getDeclaredField("id");
      field.setAccessible(true);
      field.set(step, 10L);
      return null;
    }).when(history).saveStep(any());
    var submission = new StepSubmission("inspection", 3L, Map.of("check", false), null, null, 1L, false, "CORRECT_AND_RETEST");
    var result = service.submitStepAction(id.toString(), "key", submission);
    var captured = org.mockito.ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult.class);
    verify(history).saveResult(captured.capture());
    when(history.result(id, "key")).thenReturn(Optional.of(captured.getValue()));
    assertEquals(result, service.submitStepAction(id.toString(), "key", submission));
    assertTrue(mapper.readValue(job.getCursor(), ReconditionerTransitions.State.class).corrective());
    verify(history, times(1)).appendAttempt(any());
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> service.submitStepAction(id.toString(), "stale", submission)).getResponse().getStatus());
    for (int i = 0; i < 5; i++) {
      var current = mapper.readValue(job.getCursor(), ReconditionerTransitions.State.class);
      var retest = service.submitStepAction(id.toString(), "confirm-" + i,
          new StepSubmission("corrective-actions", 3L, Map.of("corrective-fix-confirm", true), null, null, current.action().actionRevision()));
      assertEquals(JobStatus.IN_PROGRESS, retest.status());
      var next = service.submitStepAction(id.toString(), "retry-" + i,
          new StepSubmission("inspection", 3L, Map.of("check", false), null, null, retest.actionRevision(), false, "CORRECT_AND_RETEST"));
      assertEquals("corrective-actions", next.stepKey());
      assertTrue(mapper.readValue(job.getCursor(), ReconditionerTransitions.State.class).corrective());
    }
    verify(history, times(11)).appendAttempt(any());
    verify(history, never()).appendEscalation(any());
  }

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
  void approvedActionHoldPersistsAttemptAndReplaysAfterResume() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    var audit = mock(JobAuditService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "evidenceService", mock(JobEvidenceService.class));
    set(service, "audit", audit);
    set(service, "configurationService", configurations);
    var rule = new nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig("check", "APPROVED_ACTION", "Check", "", false, false, null, null,
        null, false);
    var config = new nl.saxion.e6.recondition.domain.workflow.WorkflowConfig(1L, "1", java.util.List.of(
        new nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig("inspection", "Inspection", "APPROVED_ACTION", java.util.List.of(rule))));
    var id = UUID.randomUUID();
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    job.setCursor(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(ReconditionerTransitions.start(id.toString(), config)));
    var user = new User();
    user.setId(3L);
    when(authorization.access(false)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    var payload = JobServiceSnapshotTest.payload();
    payload.setPayload(payload.getPayload().replace("INSPECTION_POINT", "APPROVED_ACTION"));
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(payload);
    doAnswer(invocation -> {
      var step = invocation.getArgument(0);
      Field field = step.getClass().getDeclaredField("id");
      field.setAccessible(true);
      field.set(step, 10L);
      return null;
    }).when(history).saveStep(any());
    var submission = new StepSubmission("inspection", 3L, Map.of("check", false), null, "reason", 1L, false, "HOLD");
    var held = service.submitStepAction(id.toString(), "hold", submission);
    assertEquals(JobStatus.ON_HOLD, held.status());
    assertEquals(2, held.actionRevision());
    var captured = org.mockito.ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult.class);
    verify(history).saveResult(captured.capture());
    when(history.result(id, "hold")).thenReturn(Optional.of(captured.getValue()));
    assertEquals(3, service.changeHold(id.toString(), "resume", 2L, null, true).actionRevision());
    assertEquals(held, service.submitStepAction(id.toString(), "hold", submission));
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> service.submitStepAction(id.toString(), "new", submission)).getResponse().getStatus());
    verify(history, times(1)).appendAttempt(any());
    verify(audit, times(1)).appendHuman(eq(job), eq(user), eq("STEP_SUBMITTED"), contains("HOLD"));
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
  void resolutionStoresHandoffAndHistoryForSafetyStop() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    var audit = mock(JobAuditService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "configurationService", configurations);
    set(service, "audit", audit);
    var id = UUID.randomUUID();
    var initial = ReconditionerTransitions.start(id.toString(), JobServiceSnapshotTest.configuration());
    var stopped = ReconditionerTransitions.submit(JobServiceSnapshotTest.configuration(), initial,
        new StepSubmission("inspection", 3L, Map.of("check", false), null, null, 1L, true, null));
    var job = new Job(id, 1, 2, 3, 4, "SAFETY_STOP", OffsetDateTime.now());
    var json = new com.fasterxml.jackson.databind.ObjectMapper();
    job.setCursor(json.writeValueAsString(stopped));
    var user = new User();
    user.setId(3L);
    when(authorization.access(true)).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(JobServiceSnapshotTest.payload());
    var result = service.resolveEscalation(id.toString(),
        new EscalationResolution(999L, "RETRY_STEP", "reviewed", "wear gloves"));
    assertEquals(3L, result.reviewHandoff().supervisorId());
    assertEquals("wear gloves", result.reviewHandoff().operatorInstructions());
    assertEquals(result, json.readValue(job.getCurrentAction(), nl.saxion.e6.recondition.domain.workflow.StepAction.class));
    verify(history).appendEscalation(any());
    verify(authorization).authorizeOwner(user, job);
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class, () ->
        service.resolveEscalation(id.toString(), new EscalationResolution(999L, "RETRY_STEP", "reviewed")))
        .getResponse().getStatus());
    verify(history, times(1)).appendEscalation(any());
    set(service, "evidenceService", mock(JobEvidenceService.class));
    when(authorization.access(false)).thenReturn(user);
    doAnswer(invocation -> {
      var step = invocation.getArgument(0);
      Field field = step.getClass().getDeclaredField("id");
      field.setAccessible(true);
      field.set(step, 10L);
      return null;
    }).when(history).saveStep(any());
    var completed = service.submitStepAction(id.toString(), "after-review",
        new StepSubmission("inspection", 3L, Map.of("check", true), null, null, result.actionRevision()));
    assertEquals(JobStatus.COMPLETED, completed.status());
    assertEquals(result.reviewHandoff(), completed.reviewHandoff());
    assertEquals(completed, json.readValue(job.getCurrentAction(), nl.saxion.e6.recondition.domain.workflow.StepAction.class));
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

  @Test
  void reviewAndTechnicianLookupEnforceRolesAndJobOrganization() throws Exception {
    var service = new JobService();
    var authorization = new JobAuthorization();
    var identity = mock(nl.saxion.e6.recondition.security.SecurityIdentity.class);
    var jobs = mock(nl.saxion.e6.recondition.repository.JobDao.class);
    var users = mock(nl.saxion.e6.recondition.repository.UserDao.class);
    var configurations = mock(ConfigurationService.class);
    var history = mock(JobHistoryDao.class);
    set(authorization, "identity", identity);
    set(authorization, "jobs", jobs);
    set(service, "authorization", authorization);
    set(service, "users", users);
    set(service, "configurationService", configurations);
    set(service, "history", history);
    var user = new User();
    user.setId(3L);
    user.setStatus(nl.saxion.e6.recondition.domain.UserStatusType.ACTIVE);
    var organization = new nl.saxion.e6.recondition.domain.entity.Organization();
    organization.setId(1L);
    user.setOrganization(organization);
    when(identity.getRealUser()).thenReturn(user);
    var id = UUID.randomUUID();
    var job = new Job(id, 2, 2, 3, 4, "SAFETY_STOP", OffsetDateTime.now());
    when(jobs.find(id)).thenReturn(Optional.of(job));
    when(jobs.lock(id)).thenReturn(Optional.of(job));
    var resolution = new EscalationResolution(999L, "RETRY_STEP", "reviewed");
    user.setRoles(java.util.Set.of("operator"));
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> service.resolveEscalation(id.toString(), resolution));
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> service.getJobTechnicians(id.toString()));
    for (var role : java.util.List.of("technician", "supervisor")) {
      user.setRoles(java.util.Set.of(role));
      assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> service.resolveEscalation(id.toString(), resolution));
      assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> service.getJobTechnicians(id.toString()));
    }
    verifyNoInteractions(users, configurations, history);
  }

  @Test
  void rejectedReviewAndStaleOrTerminalSubmissionDoNotWriteHistory() throws Exception {
    var service = new JobService();
    var authorization = mock(JobAuthorization.class);
    var history = mock(JobHistoryDao.class);
    var configurations = mock(ConfigurationService.class);
    set(service, "authorization", authorization);
    set(service, "history", history);
    set(service, "configurationService", configurations);
    set(service, "evidenceService", mock(JobEvidenceService.class));
    var id = UUID.randomUUID();
    var config = JobServiceSnapshotTest.configuration();
    var initial = ReconditionerTransitions.start(id.toString(), config);
    var job = new Job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    var json = new com.fasterxml.jackson.databind.ObjectMapper();
    job.setCursor(json.writeValueAsString(initial));
    var user = new User();
    user.setId(3L);
    when(authorization.access(anyBoolean())).thenReturn(user);
    when(authorization.job(id.toString(), true)).thenReturn(job);
    when(configurations.getConfigurationPayloadById(4L)).thenReturn(JobServiceSnapshotTest.payload());
    var stopped = ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 3L, Map.of("check", false), null, null, 1L, true, null));
    job.setCursor(json.writeValueAsString(stopped));
    for (var invalid : java.util.List.of(new EscalationResolution(3L, "RETRY_STEP", " "),
        new EscalationResolution(3L, "UNKNOWN", "reviewed"))) {
      assertEquals(400, assertThrows(jakarta.ws.rs.ClientErrorException.class, () ->
          service.resolveEscalation(id.toString(), invalid)).getResponse().getStatus());
    }
    job.setCursor(json.writeValueAsString(initial));
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class, () ->
        service.resolveEscalation(id.toString(), new EscalationResolution(3L, "RETRY_STEP", "reviewed"))).getResponse().getStatus());
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class, () ->
        service.submitStepAction(id.toString(), "stale", new StepSubmission("inspection", 3L, Map.of("check", true), null, null, 0L))).getResponse().getStatus());
    var completed = ReconditionerTransitions.submit(config, initial,
        new StepSubmission("inspection", 3L, Map.of("check", true), null, null, 1L));
    job.setCursor(json.writeValueAsString(completed));
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class, () ->
        service.resolveEscalation(id.toString(), new EscalationResolution(3L, "SCRAP_DEVICE", "reviewed"))).getResponse().getStatus());
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class, () ->
        service.submitStepAction(id.toString(), "terminal", new StepSubmission("inspection", 3L, Map.of("check", true), null, null, 1L))).getResponse().getStatus());
    verify(history, never()).appendEscalation(any());
    verify(history, never()).saveStep(any());
    verify(history, never()).saveResult(any());
  }

  private static void set(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}