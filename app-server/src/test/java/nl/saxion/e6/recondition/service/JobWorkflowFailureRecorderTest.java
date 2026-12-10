package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import java.lang.reflect.Field;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobAudit;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.JobAuditDao;
import nl.saxion.e6.recondition.repository.JobDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class JobWorkflowFailureRecorderTest {
  private JobWorkflowFailureRecorder recorder;
  private JobDao jobs;
  private JobRevisionBoundary revisions;
  private JobAuditDao audits;
  private JobWorkflowPersistence runtime;
  private ConfigurationPayloadDao payloads;
  private ObjectMapper json;

  private Organization organization;
  private Device device;
  private User operator;
  private ConfigurationPayload configurationPayload;
  private String sampleSnapshotJson;

  @BeforeEach
  void setUp() throws Exception {
    jobs = mock(JobDao.class);
    revisions = mock(JobRevisionBoundary.class);
    audits = mock(JobAuditDao.class);
    runtime = mock(JobWorkflowPersistence.class);
    payloads = mock(ConfigurationPayloadDao.class);
    json = new ObjectMapper();

    recorder = new JobWorkflowFailureRecorder();
    recorder.jobs = jobs;
    recorder.revisions = revisions;
    recorder.audits = audits;
    recorder.runtime = runtime;
    recorder.payloads = payloads;
    recorder.json = json;

    organization = mock(Organization.class);
    when(organization.getId()).thenReturn(101L);
    device = mock(Device.class);
    when(device.getId()).thenReturn(202L);
    operator = mock(User.class);
    when(operator.getId()).thenReturn(303L);
    configurationPayload = mock(ConfigurationPayload.class);
    when(configurationPayload.getId()).thenReturn(404L);
    when(configurationPayload.getSchemaVersion()).thenReturn(WorkflowSnapshotResolver.SNAPSHOT_SCHEMA);

    sampleSnapshotJson = json.writeValueAsString(new WorkflowSnapshot(
        WorkflowSnapshot.FORMAT_VERSION,
        List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1, nl.saxion.e6.recondition.domain.ConfigVersionStateType.PUBLISHED,
            new WorkflowSnapshot.SourceConfigurationSet(1L, "Config", nl.saxion.e6.recondition.domain.ConfigSetScopeType.GLOBAL))),
        List.of(new WorkflowSnapshot.Section("s1", "general", "General", nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK,
            List.of(new WorkflowSnapshot.Rule("r1", nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE, "Check 1", "instructions",
                null, WorkflowSnapshot.HazardousAnswer.YES, WorkflowSnapshot.EscalationPriority.NORMAL)),
            null, null, null)),
        java.util.Map.of(), false, false));
    when(configurationPayload.getPayload()).thenReturn(sampleSnapshotJson);
    when(payloads.find(404L)).thenReturn(Optional.of(configurationPayload));
    when(audits.insertIfAbsent(any())).thenReturn(true);
  }

  private Job createJob(long id, JobStatus status, long version, String cursorJson, String escalationContext) throws Exception {
    var job = new Job(id, organization, device, operator, configurationPayload, status, OffsetDateTime.now());
    job.setCursor(cursorJson);
    job.setEscalationContext(escalationContext);
    setVersion(job, version);
    return job;
  }

  private void setVersion(Job job, long version) throws Exception {
    Field field = Job.class.getDeclaredField("version");
    field.setAccessible(true);
    field.setLong(job, version);
  }

  @Test
  void transactionalAnnotationIsRequiresNew() throws Exception {
    var method = JobWorkflowFailureRecorder.class.getMethod("record",
        Long.class, long.class, long.class, String.class, String.class, Throwable.class);
    var annotation = method.getAnnotation(Transactional.class);
    assertNotNull(annotation);
    assertEquals(Transactional.TxType.REQUIRES_NEW, annotation.value());
    assertEquals(Exception.class, annotation.rollbackOn()[0]);
  }

  @Test
  void record_ActiveJob_TransitionsToFailed() throws Exception {
    var cursor = new WorkflowCursor("s1", "r1");
    var cursorJson = json.writeValueAsString(cursor);
    var job = createJob(1L, JobStatus.IN_PROGRESS, 3L, cursorJson, null);

    when(revisions.lock(1L, 101L)).thenReturn(Optional.of(job));
    when(runtime.readState(1L, 101L)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(sampleSnapshotJson, WorkflowLifecycle.IN_PROGRESS, cursor, 3L)));
    when(runtime.readEvents(1L, 101L)).thenReturn(List.of(
        new JobWorkflowPersistence.Event(1L, "START", List.of(), new nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation(List.of()), null)
    ));

    var failure = new RuntimeException("unexpected worker failure");
    recorder.record(1L, 101L, 3L, "issuer", "subject", failure);

    assertEquals(JobStatus.FAILED, job.getStatus());
    assertNull(job.getEscalationContext());

    verify(runtime).write(eq(1L), eq(101L), eq(3L), eq(sampleSnapshotJson),
        eq(WorkflowLifecycle.FAILED), eq(cursor), eq("FAILURE"), anyList(), any());

    var auditCaptor = ArgumentCaptor.forClass(JobAudit.class);
    verify(audits).insertIfAbsent(auditCaptor.capture());
    var audit = auditCaptor.getValue();
    assertEquals(1L, audit.getId().jobId());
    assertEquals(101L, audit.getOrganizationId());
    assertEquals("WORKFLOW_FAILURE", audit.getEventType());
    assertEquals("issuer", audit.getActorIssuer());
    assertEquals("subject", audit.getActorSubject());
    assertTrue(audit.getDetail().contains("\"previous\":\"IN_PROGRESS\""));
    assertTrue(audit.getDetail().contains("\"next\":\"FAILED\""));
    assertTrue(audit.getDetail().contains("\"changed\":false"));
    assertTrue(audit.getDetail().contains("unexpected worker failure"));

    verify(jobs).flush();
  }

  @Test
  void record_EscalatedJob_TransitionsToFailedAndClearsEscalationContext() throws Exception {
    var cursor = new WorkflowCursor("s1", "r1");
    var cursorJson = json.writeValueAsString(cursor);
    var job = createJob(10L, JobStatus.ESCALATED, 3L, cursorJson, "NORMAL");

    when(revisions.lock(10L, 101L)).thenReturn(Optional.of(job));
    when(runtime.readState(10L, 101L)).thenReturn(Optional.empty());

    var failure = new RuntimeException("escalated failure");
    recorder.record(10L, 101L, 3L, "issuer", "subject", failure);

    assertEquals(JobStatus.FAILED, job.getStatus());
    assertNull(job.getEscalationContext());

    var auditCaptor = ArgumentCaptor.forClass(JobAudit.class);
    verify(audits).insertIfAbsent(auditCaptor.capture());
    var audit = auditCaptor.getValue();
    assertEquals("WORKFLOW_FAILURE", audit.getEventType());
    assertTrue(audit.getDetail().contains("\"previous\":\"ESCALATED\""));
    assertTrue(audit.getDetail().contains("\"next\":\"FAILED\""));
    assertTrue(audit.getDetail().contains("\"changed\":false"));

    verify(jobs).flush();
  }

  @Test
  void record_TerminalJob_PreservesTerminalStatusWithoutWorkflowTransition() throws Exception {
    var cursor = new WorkflowCursor("s1", "r1");
    var cursorJson = json.writeValueAsString(cursor);
    var job = createJob(2L, JobStatus.COMPLETED, 5L, cursorJson, null);

    when(revisions.lock(2L, 101L)).thenReturn(Optional.of(job));

    var failure = new IllegalStateException("stale request on closed job");
    recorder.record(2L, 101L, 5L, "issuer", "subject", failure);

    // Terminal status is NOT changed to FAILED
    assertEquals(JobStatus.COMPLETED, job.getStatus());
    // runtime.write is NOT called for terminal job
    verify(runtime, never()).write(anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), any(), any());

    var auditCaptor = ArgumentCaptor.forClass(JobAudit.class);
    verify(audits).insertIfAbsent(auditCaptor.capture());
    var audit = auditCaptor.getValue();
    assertEquals("WORKFLOW_FAILURE", audit.getEventType());
    assertTrue(audit.getDetail().contains("\"previous\":\"COMPLETED\""));
    assertTrue(audit.getDetail().contains("\"next\":\"COMPLETED\""));
    assertTrue(audit.getDetail().contains("\"changed\":false"));

    verify(jobs).flush();
  }

  @Test
  void record_ConcurrentlyChangedJob_PreservesStateWithoutTransition() throws Exception {
    var cursor = new WorkflowCursor("s1", "r1");
    var cursorJson = json.writeValueAsString(cursor);
    // Job has version 4, but attempt observed revision 3
    var job = createJob(3L, JobStatus.IN_PROGRESS, 4L, cursorJson, null);

    when(revisions.lock(3L, 101L)).thenReturn(Optional.of(job));

    var failure = new RuntimeException("concurrent failure");
    recorder.record(3L, 101L, 3L, "issuer", "subject", failure);

    // Concurrently changed job status is NOT changed to FAILED
    assertEquals(JobStatus.IN_PROGRESS, job.getStatus());
    // runtime.write is NOT called
    verify(runtime, never()).write(anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), any(), any());

    var auditCaptor = ArgumentCaptor.forClass(JobAudit.class);
    verify(audits).insertIfAbsent(auditCaptor.capture());
    var audit = auditCaptor.getValue();
    assertEquals("WORKFLOW_FAILURE", audit.getEventType());
    assertTrue(audit.getDetail().contains("\"previous\":\"IN_PROGRESS\""));
    assertTrue(audit.getDetail().contains("\"next\":\"IN_PROGRESS\""));
    assertTrue(audit.getDetail().contains("\"changed\":true"));

    verify(jobs).flush();
  }

  @Test
  void record_CorruptOrMissingState_MarksJobFailedWithoutCrashing() throws Exception {
    var cursor = new WorkflowCursor("s1", "r1");
    var cursorJson = json.writeValueAsString(cursor);
    var job = createJob(4L, JobStatus.IN_PROGRESS, 2L, cursorJson, null);

    when(revisions.lock(4L, 101L)).thenReturn(Optional.of(job));
    // State is missing from runtime table
    when(runtime.readState(4L, 101L)).thenReturn(Optional.empty());

    var failure = new RuntimeException("missing state error");
    recorder.record(4L, 101L, 2L, "issuer", "subject", failure);

    // Job is still safely marked FAILED in the database
    assertEquals(JobStatus.FAILED, job.getStatus());
    // runtime.write is NOT called because state was null
    verify(runtime, never()).write(anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), any(), any());

    var auditCaptor = ArgumentCaptor.forClass(JobAudit.class);
    verify(audits).insertIfAbsent(auditCaptor.capture());
    var audit = auditCaptor.getValue();
    assertEquals("WORKFLOW_FAILURE", audit.getEventType());
    assertTrue(audit.getDetail().contains("\"previous\":\"IN_PROGRESS\""));
    assertTrue(audit.getDetail().contains("\"next\":\"FAILED\""));
    assertTrue(audit.getDetail().contains("\"changed\":false"));

    verify(jobs).flush();
  }

  @Test
  void record_MissingJob_ThrowsIllegalStateException() {
    when(revisions.lock(99L, 101L)).thenReturn(Optional.empty());
    assertThrows(IllegalStateException.class, () ->
        recorder.record(99L, 101L, 1L, "issuer", "subject", new RuntimeException("err")));
    verifyNoInteractions(audits, runtime);
  }

  @Test
  void record_DuplicateAudit_ThrowsIllegalStateException() throws Exception {
    var job = createJob(5L, JobStatus.COMPLETED, 1L, "{}", null);
    when(revisions.lock(5L, 101L)).thenReturn(Optional.of(job));
    when(audits.insertIfAbsent(any())).thenReturn(false);

    assertThrows(IllegalStateException.class, () ->
        recorder.record(5L, 101L, 1L, "issuer", "subject", new RuntimeException("duplicate audit err")));
  }
}
