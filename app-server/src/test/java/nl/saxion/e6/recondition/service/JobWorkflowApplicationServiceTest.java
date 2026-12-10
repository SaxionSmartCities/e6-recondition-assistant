package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.OptimisticLockException;
import jakarta.ws.rs.ForbiddenException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.repository.JobStartRequestDao;
import nl.saxion.e6.recondition.domain.projection.JobStartRequestDetails;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JobWorkflowApplicationServiceTest {
  private final JobWorkflowApplicationService service = new JobWorkflowApplicationService();
  private final Long id = 1L;
  private final WorkflowCursor cursor = new WorkflowCursor("s", "r");
  private final String snapshot = "{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":1,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":1,\"displayName\":\"Test\",\"scopeType\":\"GLOBAL\"}}],\"sections\":[{\"occurrenceId\":\"s\",\"sectionKey\":\"s\",\"displayName\":\"S\",\"phase\":\"INSPECTION\",\"rules\":[{\"ruleId\":\"r\",\"type\":\"INSPECTION_POINT\",\"displayName\":\"R\",\"weight\":0}]}]}";
  private Job job;
  private User user;
  private JobWorkflowPersistence.Event start;

  @BeforeEach
  void setUp() throws Exception {
    service.authorization = new JobAuthorization();
    service.authorization.identity = mock(SecurityIdentity.class);
    service.authorization.tokenMapper = mock(KeycloakJwtUserMapper.class);
    service.authorization.users = mock(UserDao.class);
    service.users = mock(UserDao.class);
    service.jobs = mock(JobDao.class);
    when(service.jobs.allocateId()).thenReturn(2L);
    service.revisions = new JobRevisionBoundary();
    service.revisions.jobs = service.jobs;
    service.startIdempotency = mock(JobStartRequestDao.class);
    service.runtime = mock(JobWorkflowPersistence.class);
    service.payloads = mock(ConfigurationPayloadDao.class);
    service.audit = mock(JobAuditService.class);
    service.requirements = mock(nl.saxion.e6.recondition.repository.WorkflowEvidenceRequirementDao.class);
    service.resolutionRequests = mock(nl.saxion.e6.recondition.repository.WorkflowEvidenceResolutionRequestDao.class);
    service.waivers = mock(nl.saxion.e6.recondition.repository.WorkflowEvidenceWaiverDao.class);
    service.corrections = mock(nl.saxion.e6.recondition.repository.WorkflowEvidenceCorrectionDao.class);
    service.evidence = mock(WorkflowEvidenceAssociationService.class);
    service.deviceService = mock(DeviceService.class);
    service.resolver = mock(WorkflowSnapshotResolver.class);
    service.availabilityResolver = mock(WorkflowAvailabilityChecker.class);
    service.json = new ObjectMapper();
    var org = new Organization(); org.setId(1L); org.setManagedId("org"); org.setStatus(OrgStatusType.ACTIVE);
    user = new User(); user.setId(2L); user.setIssuer("issuer"); user.setSubject("subject");
    user.setOrganization(org); user.setStatus(UserStatusType.ACTIVE); user.setRoles(Set.of("operator"));
    var token = mock(JsonWebToken.class);
    when(service.authorization.identity.getToken()).thenReturn(token);
    when(service.authorization.identity.getRealUser()).thenReturn(user);
    when(service.authorization.tokenMapper.mapToUser(token)).thenReturn(user);
    when(service.authorization.users.findByIssuerSubject(anyString(), anyString(), anyString())).thenReturn(Optional.of(user));
    job = nl.saxion.e6.recondition.JobFixtures.job(id, 1, 3, 2, 4, "IN_PROGRESS", OffsetDateTime.now());
    job.setCursor(service.json.writeValueAsString(cursor));
    when(service.jobs.lock(id, 1)).thenReturn(Optional.of(job));
    var payload = new ConfigurationPayload(); payload.setPayload(snapshot); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.IN_PROGRESS, cursor, 0)));
    start = new JobWorkflowPersistence.Event(1, "START", List.of(), new WorkflowInvalidation(List.of()));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start));
  }

  @Test
  void repairDecisionsPersistTransitionsAndRejectUnrelatedFinalEvidence() {
    user.setRoles(Set.of("technician"));
    job.setStatus(JobStatus.IN_REPAIR);
    var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.REPAIR,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "repair");
    var history = List.of(start, new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(),
        new WorkflowInvalidation(List.of()), null, cursor),
        new JobWorkflowPersistence.Event(3, "REVIEW", List.of(), new WorkflowInvalidation(List.of()), review));
    when(service.runtime.readEvents(id, 1)).thenReturn(history);
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.IN_REPAIR, cursor, 0)));
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(id, 0,
        WorkflowExecution.RepairDecision.REPAIR_DONE, "reason", Set.of(UUID.randomUUID())));
    for (var decision : WorkflowExecution.RepairDecision.values()) {
      job.setStatus(JobStatus.IN_REPAIR);
      orchestrator.repairDecision(id, 0, decision, "reason", Set.of());
      var expected = switch (decision) {
        case REPAIR_DONE -> WorkflowLifecycle.REPAIRED;
        case HOLD -> WorkflowLifecycle.ON_HOLD;
        case SCRAP_DEVICE -> WorkflowLifecycle.SCRAPPED;
      };
      verify(service.runtime).writeRepairDecision(eq(id), eq(1L), eq(0L), eq(snapshot), eq(expected), eq(cursor),
          eq(new WorkflowInvalidation(List.of())), eq(new JobWorkflowPersistence.RepairDecision(cursor, decision,
              "issuer", "subject", "reason")));
      assertEquals(expected.name(), job.getStatus().name());
    }
  }

  @Test
  void repairDecisionRejectsOperatorsStaleRequestsAndWrongLifecycle() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(ForbiddenException.class, () -> orchestrator.repairDecision(id, 0,
        WorkflowExecution.RepairDecision.REPAIR_DONE, "reason", Set.of()));
    user.setRoles(Set.of("technician"));
    assertThrows(OptimisticLockException.class, () -> orchestrator.repairDecision(id, 5,
        WorkflowExecution.RepairDecision.REPAIR_DONE, "reason", Set.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(id, 0,
        WorkflowExecution.RepairDecision.REPAIR_DONE, "reason", Set.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(id, 0,
        WorkflowExecution.RepairDecision.REPAIR_DONE, " ", Set.of()));
    verify(service.runtime, never()).writeRepairDecision(any(), anyLong(), anyLong(), any(), any(), any(), any(), any());
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void correctionRejectsUnauthorizedAndClosedJobs() {
    UUID original = UUID.randomUUID();
    UUID replacement = UUID.randomUUID();
    user.setId(9L);
    assertThrows(ForbiddenException.class,
        () -> service.correctEvidence(id, 0, original, original, replacement, "reason", "token"));
    user.setId(2L);
    assertThrows(OptimisticLockException.class,
        () -> service.correctEvidence(id, 1, original, original, replacement, "reason", "token"));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.COMPLETED, cursor, 0)));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.correctEvidence(id, 0, original, original, replacement, "reason", "token"));
    verifyNoInteractions(service.evidence);
  }

  @Test
  void evidenceReadUsesVerifiedRolesAndJobOrganizationForPermissions() {
    when(service.jobs.find(id)).thenReturn(Optional.of(job));
    var operator = service.evidenceRequirements(id);
    assertTrue(operator.canAttach());
    assertFalse(operator.canWaive());
    assertTrue(operator.requirements().isEmpty());
    user.setRoles(Set.of("technician"));
    var technician = service.evidenceRequirements(id);
    assertTrue(technician.canAttach());
    assertTrue(technician.canWaive());
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.COMPLETED, cursor, 0)));
    var closed = service.evidenceRequirements(id);
    assertFalse(closed.canAttach());
    assertFalse(closed.canWaive());
    user.getOrganization().setId(3L);
    assertThrows(ForbiddenException.class, () -> service.evidenceRequirements(id));
  }

  @Test
  void resolutionChecksPermissionsRevisionAndExactRetry() {
    var requirement = mock(nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceRequirement.class);
    when(requirement.getId()).thenReturn(7L);
    var event = mock(nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent.class);
    when(event.getId()).thenReturn(1L);
    when(requirement.getEvent()).thenReturn(event);
    when(requirement.getContext()).thenReturn(nl.saxion.e6.recondition.domain.EvidenceContext.INTAKE);
    when(service.requirements.findOutstandingByJob(id)).thenReturn(List.of(requirement), List.of());
    UUID photo = UUID.randomUUID();
    service.resolveEvidence(id, 0, 7, "request", photo, null);
    verify(service.evidence).associate(List.of(photo), user, id, null, 1,
        nl.saxion.e6.recondition.domain.EvidenceContext.INTAKE, null, null);
    verify(service.audit).appendHuman(eq(job), eq(user), eq("EVIDENCE_ATTACHED"), anyString());
    var request = new nl.saxion.e6.recondition.repository.WorkflowEvidenceResolutionRequestDao.Request(2, 7, 0, photo, null);
    when(service.resolutionRequests.find(id, "request")).thenReturn(request);
    service.resolveEvidence(id, 0, 7, "request", photo, null);
    verify(service.evidence, times(1)).associate(any(), any(), any(), any(), anyLong(), any(), any(), any());
    assertThrows(JobWorkflowApplicationService.StartConflict.class,
        () -> service.resolveEvidence(id, 0, 7, "request", UUID.randomUUID(), null));
    assertThrows(OptimisticLockException.class, () -> service.resolveEvidence(id, 1, 7, "stale", photo, null));
    assertThrows(ForbiddenException.class, () -> service.resolveEvidence(id, 0, 7, "waiver", null, "unsafe"));
  }

  @Test
  void technicianCanWaiveOutstandingRequirementWithReason() {
    user.setRoles(Set.of("technician"));
    var requirement = mock(nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceRequirement.class);
    when(requirement.getId()).thenReturn(7L);
    when(service.requirements.findOutstandingByJob(id)).thenReturn(List.of(requirement), List.of());
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.resolveEvidence(id, 0, 7, "bad", null, "  "));
    service.resolveEvidence(id, 0, 7, "waiver", null, "unsafe");
    verify(service.waivers).persist(argThat(waiver -> waiver.getRequirement() == requirement
        && waiver.getActor() == user && waiver.getReason().equals("unsafe")));
    verify(service.audit).appendHuman(eq(job), eq(user), eq("EVIDENCE_WAIVED"), anyString());
  }

  @Test
  void startAcceptsPhotoRequirementsAndCreatesIntakeRequirement() throws Exception {
    service.devices = mock(nl.saxion.e6.recondition.repository.DeviceDao.class);
    var type = new nl.saxion.e6.recondition.domain.entity.DeviceType();
    when(service.deviceService.findDeviceType(101L)).thenReturn(Optional.of(type));
    when(service.startIdempotency.insert(anyLong(), anyLong(), anyString(), anyLong(), anyString(), anyLong())).thenReturn(true);
    var payload = new ConfigurationPayload();
    payload.setId(4L);
    when(service.resolver.resolveAndPersist(type, user.getOrganization())).thenReturn(payload);
    var required = snapshot.replace("\"formatVersion\":3", "\"formatVersion\":3,\"intakePhotoRequired\":true,\"finalPhotoRequired\":true")
        .replace("\"weight\":0", "\"weight\":0,\"photoRequired\":true");
    payload.setPayload(required);
    var device = mock(nl.saxion.e6.recondition.domain.entity.Device.class);
    when(device.getId()).thenReturn(3L);
    when(service.devices.register(1L, "serial", 101L)).thenReturn(device);
    when(service.runtime.readState(any(), eq(1L))).thenReturn(Optional.empty(),
        Optional.of(new JobWorkflowPersistence.State(required, WorkflowLifecycle.IN_PROGRESS, cursor, 0)));
    when(service.runtime.readEvents(any(), eq(1L))).thenReturn(List.of(), List.of(start));
    var started = service.start(101L, "serial", "token");
    verify(service.requirements).create(started.jobId(), 1, nl.saxion.e6.recondition.domain.EvidenceContext.INTAKE, null, null, null);
  }

  @Test
  void previewIsReadOnlyAndChecksAuthorizationRevisionAndCursor() {
    assertEquals(new JobWorkflowApplicationService.AnswerPreview(0, WorkflowExecution.Status.COMPLETED),
        service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(OptimisticLockException.class, () -> service.previewAnswer(id, 1, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.previewAnswer(id, 0, new WorkflowCursor("s", "wrong"), WorkflowOutcome.Answer.PASS));
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    assertThrows(ForbiddenException.class, () -> service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
    verify(service.jobs, never()).flush();
    verifyNoInteractions(service.audit);
    assertEquals(JobStatus.IN_PROGRESS, job.getStatus());
  }

  @Test
  void outstandingIntakeBlocksProgressButNotSafetyEscalation() {
    var requirement = mock(nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceRequirement.class);
    when(requirement.getContext()).thenReturn(nl.saxion.e6.recondition.domain.EvidenceContext.INTAKE);
    when(service.requirements.findOutstandingByJob(id)).thenReturn(List.of(requirement));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    var safety = snapshot.replace("INSPECTION_POINT", "SAFETY_GATE")
        .replace("\"weight\":0", "\"weight\":0,\"hazardousAnswer\":\"YES\"");
    var payload = new ConfigurationPayload(); payload.setPayload(safety); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(safety, WorkflowLifecycle.IN_PROGRESS, cursor, 0)));
    assertNull(service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.FAIL).disposition());
  }

  @Test
  void requiredDefectPhotoRejectsMissingEvidence() {
    var required = snapshot.replace("\"weight\":0", "\"weight\":0,\"photoRequired\":true");
    var payload = new ConfigurationPayload(); payload.setPayload(required); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(required, WorkflowLifecycle.IN_PROGRESS, cursor, 0)));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.answer(id, 0, cursor, WorkflowOutcome.Answer.FAIL));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
  }

  @Test
  void previewComputesScrapAndNonfinalOutcomes() {
    var scored = snapshot.replace("\"weight\":0", "\"weight\":1")
        .replace("\"phase\":\"INSPECTION\",", "\"phase\":\"INSPECTION\",\"scrapCutoff\":5,\"escalationCutoff\":5,");
    var payload = new ConfigurationPayload(); payload.setPayload(scored); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(scored, WorkflowLifecycle.IN_PROGRESS, cursor, 0)));
    assertEquals(WorkflowExecution.Status.SCRAPPED, service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.FAIL).disposition());
    assertEquals(WorkflowExecution.Status.COMPLETED, service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.PASS).disposition());
    verifyNoInteractions(service.audit);
  }

  @Test
  void previewReplaysMultipleInvalidationsAndSafetyEscalation() throws Exception {
    var safety = snapshot.replace("INSPECTION\",\"rules\":[", "SAFETY_CHECK\",\"rules\":[{\"ruleId\":\"one\",\"type\":\"INSPECTION_POINT\",\"displayName\":\"One\",\"weight\":0},{\"ruleId\":\"two\",\"type\":\"INSPECTION_POINT\",\"displayName\":\"Two\",\"weight\":0},")
        .replace("\"type\":\"INSPECTION_POINT\",\"displayName\":\"R\",\"weight\":0", "\"type\":\"SAFETY_GATE\",\"displayName\":\"R\",\"weight\":0,\"hazardousAnswer\":\"YES\"");
    var one = new WorkflowCursor("s", "one");
    var two = new WorkflowCursor("s", "two");
    var payload = new ConfigurationPayload(); payload.setPayload(safety); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(safety, WorkflowLifecycle.IN_PROGRESS, cursor, 0)));
    var none = new WorkflowInvalidation(List.of());
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(one, WorkflowOutcome.Answer.PASS)), none),
        new JobWorkflowPersistence.Event(3, "ANSWER", List.of(new WorkflowOutcome(two, WorkflowOutcome.Answer.PASS)), none),
        new JobWorkflowPersistence.Event(4, "HOLD", List.of(), none, null, cursor),
        new JobWorkflowPersistence.Event(5, "RESUME", List.of(), new WorkflowInvalidation(List.of(one, two)), null, cursor),
        new JobWorkflowPersistence.Event(6, "ANSWER", List.of(new WorkflowOutcome(one, WorkflowOutcome.Answer.FAIL)), none),
        new JobWorkflowPersistence.Event(7, "ANSWER", List.of(new WorkflowOutcome(two, WorkflowOutcome.Answer.PASS)), none)));
    assertNull(service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.FAIL).disposition());
    assertEquals(WorkflowExecution.Status.COMPLETED, service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.PASS).disposition());
    verifyNoInteractions(service.audit);
  }

  @Test
  void technicianLookupRequiresAnActiveUrgentEscalationAndJobReadAccess() {
    when(service.jobs.find(id)).thenReturn(Optional.of(job));
    assertTrue(service.technicians(id).isEmpty());
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ESCALATED, cursor, 1)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), new WorkflowInvalidation(List.of()), null, cursor)));
    assertTrue(service.technicians(id).isEmpty());
    verifyNoInteractions(service.users);

    var urgentSnapshot = snapshot.replace("INSPECTION_POINT", "SAFETY_GATE")
        .replace("\"weight\":0", "\"weight\":0,\"hazardousAnswer\":\"YES\",\"safetyPriority\":\"URGENT\"");
    var urgentPayload = new ConfigurationPayload(); urgentPayload.setPayload(urgentSnapshot); urgentPayload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(urgentPayload));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(urgentSnapshot, WorkflowLifecycle.ESCALATED, cursor, 1)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.FAIL)), new WorkflowInvalidation(List.of()))));
    var technician = new User(); technician.setDisplayName("Technician");
    when(service.users.findActiveTechnicians(1L)).thenReturn(List.of(technician));
    assertEquals(List.of(technician), service.technicians(id));

    user.getOrganization().setId(5L);
    clearInvocations(service.runtime);
    assertThrows(ForbiddenException.class, () -> service.technicians(id));
    verifyNoInteractions(service.runtime);
    user.setRoles(Set.of("administrator"));
    assertEquals(List.of(technician), service.technicians(id));
    verify(service.users, times(2)).findActiveTechnicians(1L);

    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ON_HOLD, cursor, 2)));
    assertTrue(service.technicians(id).isEmpty());
    when(service.runtime.readState(id, 1)).thenReturn(Optional.empty());
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.technicians(id));
    when(service.jobs.find(id)).thenReturn(Optional.empty());
    assertThrows(ForbiddenException.class, () -> service.technicians(id));
    verifyNoMoreInteractions(service.users);
  }

  @Test
  void authorizedReadUsesInstructionFromPinnedSnapshotForCurrentStatus() {
    when(service.jobs.find(id)).thenReturn(Optional.of(job));
    var pinned = snapshot.replace("\"sections\":", "\"statusInstructions\":{\"ON_HOLD\":\"Pinned hold\",\"ESCALATED\":\"Pinned escalation\"},\"sections\":");
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(pinned, WorkflowLifecycle.ON_HOLD, cursor, 1)));
    assertEquals("Pinned hold", service.read(id).statusInstruction());
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(pinned, WorkflowLifecycle.IN_PROGRESS, cursor, 2)));
    assertNull(service.read(id).statusInstruction());
    var foreignJob = nl.saxion.e6.recondition.JobFixtures.job(id, 99, 3, 2, 4, "ON_HOLD", OffsetDateTime.now());
    when(service.jobs.find(id)).thenReturn(Optional.of(foreignJob));
    assertThrows(ForbiddenException.class, () -> service.read(id));
    verify(service.runtime, times(4)).readState(id, 1);
  }

  @Test
  void pinnedInstructionsSupportConfiguredStatusesAndMissingOrBlankValues() {
    when(service.jobs.find(id)).thenReturn(Optional.of(job));
    var pinned = snapshot.replace("\"sections\":", "\"statusInstructions\":{\"ON_HOLD\":\"hold\",\"IN_REPAIR\":\"repair\",\"COMPLETED\":\"complete\",\"SCRAPPED\":\"scrap\"},\"sections\":");
    for (var entry : java.util.Map.of(WorkflowLifecycle.ON_HOLD, "hold", WorkflowLifecycle.IN_REPAIR, "repair",
        WorkflowLifecycle.COMPLETED, "complete", WorkflowLifecycle.SCRAPPED, "scrap").entrySet()) {
      when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
          new JobWorkflowPersistence.State(pinned, entry.getKey(), cursor, 1)));
      assertEquals(entry.getValue(), service.read(id).statusInstruction());
    }
    var blank = snapshot.replace("\"sections\":", "\"statusInstructions\":{\"ON_HOLD\":\"  \"},\"sections\":");
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(blank, WorkflowLifecycle.ON_HOLD, cursor, 1)));
    assertNull(service.read(id).statusInstruction());
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ON_HOLD, cursor, 1)));
    assertNull(service.read(id).statusInstruction());
  }

  @Test
  void listingUsesVerifiedOrganizationAndPagination() {
    var coworkerJob = nl.saxion.e6.recondition.JobFixtures.job(1L, 1, 3, 99, 4, "IN_PROGRESS", OffsetDateTime.now());
    when(service.jobs.workflowQueue(1L, 3, 10)).thenReturn(List.of(coworkerJob));
    assertEquals(List.of(coworkerJob), service.list(3, 10));
    verify(service.jobs).workflowQueue(1L, 3, 10);
  }

  @Test
  void listingAllowsOnlyVerifiedAdministratorsCrossOrganization() {
    var foreignJob = nl.saxion.e6.recondition.JobFixtures.job(2L, 9, 3, 99, 4, "IN_PROGRESS", OffsetDateTime.now());
    user.setRoles(Set.of("administrator"));
    when(service.jobs.workflowQueue(null, 0, 25)).thenReturn(List.of(foreignJob));
    assertEquals(List.of(foreignJob), service.list(0, 25));
    verify(service.jobs).workflowQueue(null, 0, 25);

    var tokenUser = new User(); tokenUser.setIssuer("issuer"); tokenUser.setSubject("subject");
    tokenUser.setOrganization(user.getOrganization()); tokenUser.setRoles(Set.of("operator"));
    when(service.authorization.tokenMapper.mapToUser(service.authorization.identity.getToken())).thenReturn(tokenUser);
    assertThrows(ForbiddenException.class, () -> service.list(0, 25));
    verifyNoMoreInteractions(service.jobs);
  }

  @Test
  void listingRejectsInvalidPaginationAndUnverifiedUsersBeforeQuerying() {
    assertThrows(IllegalArgumentException.class, () -> service.list(-1, 25));
    assertThrows(IllegalArgumentException.class, () -> service.list(0, 0));
    assertThrows(IllegalArgumentException.class, () -> service.list(0, 101));
    user.setStatus(UserStatusType.DISABLED);
    assertThrows(ForbiddenException.class, () -> service.list(0, 25));
    verifyNoInteractions(service.jobs);
  }

  @Test
  void reviewerDecisionsRequireRoleOrganizationRevisionAndEscalation() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(ForbiddenException.class, () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "reason"));
    user.setRoles(Set.of("technician"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, " "));
    assertThrows(OptimisticLockException.class, () -> orchestrator.review(id, 1, WorkflowExecution.Decision.RESUME, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "reason"));
    user.getOrganization().setId(2L);
    user.setRoles(Set.of("administrator"));
    assertThrows(ForbiddenException.class, () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "reason"));
    verifyNoInteractions(orchestrator.recorder);
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  void reviewPersistsDecisionAndReplaysInvalidation() {
    user.setRoles(Set.of("technician"));
    job.setStatus(JobStatus.ESCALATED);
    job.setEscalationContext("NORMAL");
    var state = new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ESCALATED, cursor, 0);
    var command = new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), new WorkflowInvalidation(List.of()), null, cursor);
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(state));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start, command));
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "checked");
    var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.RESUME,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "checked");
    verify(service.runtime).write(id, 1, 0, snapshot, WorkflowLifecycle.ON_HOLD, cursor, "REVIEW",
        List.of(), new WorkflowInvalidation(List.of()), review);
    verify(service.audit).appendHuman(eq(job), eq(user), eq("WORKFLOW_REVIEWED"), contains("checked"));
    assertEquals(JobStatus.ON_HOLD, job.getStatus());
    assertNull(job.getEscalationContext());
    var history = List.of(start, command, new JobWorkflowPersistence.Event(3, "REVIEW", List.of(),
        new WorkflowInvalidation(List.of()), review));
    var adapter = new nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration(
        assertDoesNotThrow(() -> service.json.readValue(snapshot, nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.class)));
    assertEquals(WorkflowExecution.Status.ON_HOLD, JobWorkflowPersistence.replay(adapter, history,
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ON_HOLD, cursor, 1)).status());
  }

  @Test
  void reviewerScrapAssociatesFinalEvidenceWithReviewEvent() {
    user.setRoles(Set.of("technician"));
    job.setStatus(JobStatus.ESCALATED);
    job.setEscalationContext("NORMAL");
    var state = new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ESCALATED, cursor, 0);
    var command = new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), new WorkflowInvalidation(List.of()), null, cursor);
    var event = new JobWorkflowPersistence.Event(3, "REVIEW", List.of(), new WorkflowInvalidation(List.of()));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(state));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start, command), List.of(start, command, event), List.of(start, command));
    service.evidence = mock(WorkflowEvidenceAssociationService.class);
    var photo = UUID.randomUUID();
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.review(id, 0, WorkflowExecution.Decision.SCRAP_DEVICE, "checked", Set.of(photo));
    verify(service.evidence).associate(Set.of(photo), user, id, null, 3,
        nl.saxion.e6.recondition.domain.EvidenceContext.FINAL, null, "SCRAPPED");
  }

  @Test
  void completionAssociatesFinalEvidenceWithAnswerEvent() {
    service.evidence = mock(WorkflowEvidenceAssociationService.class);
    var event = new JobWorkflowPersistence.Event(2, "ANSWER", List.of(), new WorkflowInvalidation(List.of()));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start), List.of(start, event));
    var photo = UUID.randomUUID();
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS, Set.of(), Set.of(photo));
    verify(service.evidence).associate(Set.of(photo), user, id, null, 2,
        nl.saxion.e6.recondition.domain.EvidenceContext.FINAL, null, "COMPLETED");
  }

  @Test
  void completionWithMissingFinalPhotoRecordsPendingDecisionAndRequirement() {
    var required = snapshot.replace("\"formatVersion\":3", "\"formatVersion\":3,\"finalPhotoRequired\":true");
    var payload = new ConfigurationPayload(); payload.setPayload(required); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(required, WorkflowLifecycle.IN_PROGRESS, cursor, 0)));
    var event = new JobWorkflowPersistence.Event(2, "ANSWER", List.of(), new WorkflowInvalidation(List.of()));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start), List.of(start, event));
    service.evidence = mock(WorkflowEvidenceAssociationService.class);
    service.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS);
    verify(service.runtime).write(eq(id), eq(1L), eq(0L), eq(required), eq(WorkflowLifecycle.PENDING_EVIDENCE),
        eq(cursor), eq("ANSWER"), anyList(), any());
    verify(service.requirements).create(id, 2, nl.saxion.e6.recondition.domain.EvidenceContext.FINAL, null, null, "COMPLETED");
  }

  @Test
  void replayRetainsFailedAnswerAndAppliesDecisionInvalidation() throws Exception {
    String safetySnapshot = snapshot.replace("INSPECTION_POINT", "SAFETY_GATE")
        .replace("\"weight\":0", "\"weight\":0,\"hazardousAnswer\":\"YES\"");
    var adapter = new nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration(
        service.json.readValue(safetySnapshot, nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.class));
    var failed = new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.FAIL)),
        new WorkflowInvalidation(List.of()));
    var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.RESUME,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "checked");
    var decision = new JobWorkflowPersistence.Event(3, "REVIEW", List.of(), new WorkflowInvalidation(List.of(cursor)), review);
    var state = new JobWorkflowPersistence.State(safetySnapshot, WorkflowLifecycle.ON_HOLD, cursor, 1);
    var replay = JobWorkflowPersistence.replay(adapter, List.of(start, failed, decision), state);
    assertTrue(replay.outcomes().getFirst().isEmpty());
    assertEquals(WorkflowOutcome.Answer.FAIL, failed.outcomes().getFirst().answer());
    var bad = new JobWorkflowPersistence.Event(3, "REVIEW", List.of(), new WorkflowInvalidation(List.of()), review);
    assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter, List.of(start, failed, bad), state));
  }

  @Test
  void retriesUsePersistedStartAndRejectChangedParameters() throws Exception {
    service.evidence = new WorkflowEvidenceAssociationService();
    service.evidence.associations = mock(nl.saxion.e6.recondition.repository.WorkflowEvidenceAssociationDao.class);
    when(service.startIdempotency.find(1L, 2L, "token"))
        .thenReturn(new JobStartRequestDetails(101L, "serial", id));
    assertEquals(id, service.start(101L, "serial", "token").jobId());
    verify(service.startIdempotency).insert(eq(1L), eq(2L), eq("token"), eq(101L), eq("serial"), eq(2L));
    assertThrows(JobWorkflowApplicationService.StartConflict.class, () -> service.start(102L, "serial", "token"));
    assertThrows(JobWorkflowApplicationService.StartConflict.class, () -> service.start(101L, "other", "token"));
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    assertThrows(ForbiddenException.class, () -> service.start(101L, "serial", "token"));
    verifyNoInteractions(service.deviceService, service.resolver);
  }

  @Test
  void startRetryRequiresTheSameIntakeEvidence() throws Exception {
    service.evidence = new WorkflowEvidenceAssociationService();
    service.evidence.associations = mock(nl.saxion.e6.recondition.repository.WorkflowEvidenceAssociationDao.class);
    var association = mock(nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceAssociation.class);
    var staged = mock(nl.saxion.e6.recondition.domain.entity.StagedWorkflowEvidence.class);
    var photo = UUID.randomUUID();
    when(association.getContext()).thenReturn(nl.saxion.e6.recondition.domain.EvidenceContext.INTAKE);
    when(association.getEvidence()).thenReturn(staged);
    when(staged.getId()).thenReturn(photo);
    when(staged.getStartToken()).thenReturn("token");
    when(service.evidence.associations.findByJob(id)).thenReturn(List.of(association));
    when(service.startIdempotency.find(1L, 2L, "token")).thenReturn(new JobStartRequestDetails(101L, "serial", id));
    assertEquals(id, service.start(101L, "serial", "token", Set.of(photo)).jobId());
    assertThrows(JobWorkflowApplicationService.StartConflict.class, () -> service.start(101L, "serial", "token"));
    assertThrows(JobWorkflowApplicationService.StartConflict.class,
        () -> service.start(101L, "serial", "token", Set.of(UUID.randomUUID())));
  }

  @Test
  void availabilityUsesVerifiedActorAndNonPersistingResolution() throws Exception {
    when(service.availabilityResolver.available(1L, 1L)).thenReturn(true);
    assertTrue(service.available(1L));
    verify(service.availabilityResolver).available(1L, 1L);
    verifyNoInteractions(service.jobs, service.audit);
    assertFalse(service.available(null));
    assertFalse(service.available(-1L));
    assertFalse(service.available(2L));
    when(service.availabilityResolver.available(1L, 1L)).thenThrow(new IllegalArgumentException("invalid"));
    assertFalse(service.available(1L));
    doThrow(new nl.saxion.e6.recondition.exceptions.NotFoundException("missing")).when(service.availabilityResolver).available(1L, 1L);
    assertFalse(service.available(1L));
    doThrow(new IllegalStateException("unexpected")).when(service.availabilityResolver).available(1L, 1L);
    assertThrows(IllegalStateException.class, () -> service.available(1L));
    when(service.authorization.identity.isAnonymous()).thenReturn(true);
    assertThrows(ForbiddenException.class, () -> service.available(1L));
  }

  @Test
  void readsOrganizationJobsAndAllowsAdministratorsCrossOrganizationReadOnly() {
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    when(service.jobs.find(id)).thenReturn(Optional.of(job));
    assertEquals(id, service.read(id).jobId());

    var other = new Organization(); other.setId(5L); other.setManagedId("other"); other.setStatus(OrgStatusType.ACTIVE);
    user.setOrganization(other);
    assertThrows(ForbiddenException.class, () -> service.read(id));
    user.setRoles(Set.of("administrator"));
    assertEquals(id, service.read(id).jobId());
    assertThrows(ForbiddenException.class, () -> service.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    var tokenUser = new User(); tokenUser.setIssuer("issuer"); tokenUser.setSubject("subject");
    tokenUser.setOrganization(other); tokenUser.setRoles(Set.of("operator"));
    user.setRoles(Set.of("administrator", "operator"));
    when(service.authorization.tokenMapper.mapToUser(service.authorization.identity.getToken())).thenReturn(tokenUser);
    assertThrows(ForbiddenException.class, () -> service.read(id));
    user.setOrganization(null);
    assertThrows(ForbiddenException.class, () -> service.read(id));
  }

  @Test
  void acceptsCurrentAnswerAndRecordsTransition() {
    service.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS);
    assertEquals(JobStatus.COMPLETED, job.getStatus());
    verify(service.runtime).write(eq(id), eq(1L), eq(0L), eq(snapshot), eq(WorkflowLifecycle.COMPLETED), eq(cursor),
        eq("ANSWER"), eq(List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.PASS))), any());
    verify(service.jobs).flush();
    verify(service.audit).appendHuman(eq(job), eq(user), eq("WORKFLOW_ANSWERED"), anyString());
  }

  @Test
  void rejectsStaleAndUnassignedRequests() {
    assertThrows(OptimisticLockException.class, () -> service.answer(id, 1, cursor, WorkflowOutcome.Answer.PASS));
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    assertThrows(ForbiddenException.class, () -> service.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
  }

  @Test
  void foreignAdministratorAndUnassignedCoworkerCannotExecuteOrReviewBeforeWrites() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);

    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    assertThrows(ForbiddenException.class, () -> orchestrator.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(ForbiddenException.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.TECH_REVIEW));
    assertThrows(ForbiddenException.class, () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "reason"));

    user.setRoles(Set.of("administrator"));
    user.getOrganization().setId(2L);
    // Even if a scoped lock returns the wrong job, the mutation guard must reject it.
    when(service.jobs.lock(id, 2)).thenReturn(Optional.of(job));
    assertThrows(ForbiddenException.class, () -> orchestrator.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(ForbiddenException.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.TECH_REVIEW));
    assertThrows(ForbiddenException.class, () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "reason"));

    assertEquals(JobStatus.IN_PROGRESS, job.getStatus());
    assertEquals(assertDoesNotThrow(() -> service.json.writeValueAsString(cursor)), job.getCursor());
    verifyNoInteractions(service.runtime, service.audit, orchestrator.recorder);
    verify(service.jobs, never()).flush();
  }

  @Test
  void rejectsDuplicateInitializationAndForeignMembership() {
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start, start));
    assertThrows(IllegalStateException.class, () -> service.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    var foreign = new Organization(); foreign.setManagedId("foreign");
    var tokenUser = new User(); tokenUser.setIssuer("issuer"); tokenUser.setSubject("subject");
    tokenUser.setOrganization(foreign); tokenUser.setRoles(Set.of("operator"));
    when(service.authorization.tokenMapper.mapToUser(service.authorization.identity.getToken())).thenReturn(tokenUser);
    assertThrows(ForbiddenException.class, () -> service.answer(id, 0, cursor, WorkflowOutcome.Answer.PASS));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
  }

  @Test
  void assistanceWritesAttributedEventAndReloadsBothPriorities() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.command(id, 0, cursor, WorkflowExecution.Command.TECH_REVIEW);
    assertEquals(JobStatus.ESCALATED, job.getStatus());
    assertEquals("NORMAL", job.getEscalationContext());
    verify(service.runtime).write(eq(id), eq(1L), eq(0L), eq(snapshot), eq(WorkflowLifecycle.ESCALATED),
        eq(cursor), eq("TECH_REVIEW"), eq(List.of()), any());
    verify(service.audit).appendHuman(eq(job), eq(user), eq("WORKFLOW_TECH_REVIEW"), contains("NORMAL"));
    when(service.jobs.find(id)).thenReturn(Optional.of(job));
    var pinned = snapshot.replace("\"sections\":", "\"statusInstructions\":{\"ESCALATED\":\"escalation instructions\"},\"sections\":");
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(pinned, WorkflowLifecycle.ESCALATED, cursor, 1)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), new WorkflowInvalidation(List.of()), null, cursor)));
    var reloaded = service.read(id);
    assertEquals(WorkflowExecution.Priority.NORMAL, reloaded.escalationPriority());
    assertEquals("escalation instructions", reloaded.statusInstruction());
    assertNull(reloaded.safetyEscalationPriority());
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.TECH_REVIEW));
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void assistanceRejectsStaleCursorRevisionAndUnassignedActorWithoutWrites() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(OptimisticLockException.class, () -> orchestrator.command(id, 1, cursor, WorkflowExecution.Command.TECH_REVIEW));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.command(id, 0, new WorkflowCursor("s", "other"), WorkflowExecution.Command.TECH_REVIEW));
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    assertThrows(ForbiddenException.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.TECH_REVIEW));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
    verifyNoInteractions(orchestrator.recorder, service.audit);
  }

  @Test
  void terminationRejectsInvalidRequestsUnauthorizedActorsAndStaleState() {
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(id, 0, cursor, " "));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(id, 0, cursor, null));
    assertThrows(OptimisticLockException.class, () -> orchestrator.terminate(id, 1, cursor, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.terminate(id, 0, new WorkflowCursor("s", "wrong"), "reason"));
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    assertThrows(ForbiddenException.class, () -> orchestrator.terminate(id, 0, cursor, "reason"));
    user.setRoles(Set.of("administrator"));
    user.getOrganization().setId(9L);
    when(service.jobs.lock(id, 9)).thenReturn(Optional.of(job));
    assertThrows(ForbiddenException.class, () -> orchestrator.terminate(id, 0, cursor, "reason"));
    assertEquals(JobStatus.IN_PROGRESS, job.getStatus());
    verify(service.jobs, never()).flush();
    verifyNoInteractions(service.audit, orchestrator.recorder);
  }

  @Test
  void terminationAllowsAssignedOperatorAndRejectsClosedJob() {
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.terminate(id, 0, cursor, "cannot continue");
    assertEquals(JobStatus.TERMINATED, job.getStatus());
    verify(service.audit).appendHuman(eq(job), eq(user), anyString(), contains("cannot continue"));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.TERMINATED, cursor, 0)));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.terminate(id, 0, cursor, "again"));
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void terminationAllowsUnassignedOperatorOnHoldAndTechnicianOnEscalation() {
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var none = new WorkflowInvalidation(List.of());
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99)); job.setStatus(JobStatus.ON_HOLD);
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ON_HOLD, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "HOLD", List.of(), none, null, cursor)));
    orchestrator.terminate(id, 0, cursor, "held reason");
    assertEquals(JobStatus.TERMINATED, job.getStatus());

    job.setStatus(JobStatus.ESCALATED); job.setEscalationContext("NORMAL");
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ESCALATED, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), none, null, cursor)));
    assertThrows(ForbiddenException.class, () -> orchestrator.terminate(id, 0, cursor, "escalated reason"));
    user.setRoles(Set.of("technician"));
    orchestrator.terminate(id, 0, cursor, "escalated reason");
    assertEquals(JobStatus.TERMINATED, job.getStatus());
    assertNull(job.getEscalationContext());
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void technicianCanTerminatePendingEvidenceWithoutRemovingIt() {
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    user.setRoles(Set.of("technician")); job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99)); job.setStatus(JobStatus.PENDING_EVIDENCE);
    var none = new WorkflowInvalidation(List.of());
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.PENDING_EVIDENCE, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.PASS)), none,
            null, null, true, null)));
    orchestrator.terminate(id, 0, cursor, "pending reason");
    assertEquals(JobStatus.TERMINATED, job.getStatus());
    verifyNoInteractions(service.evidence, orchestrator.recorder);
  }

  private void repairedHistory() {
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    job.setStatus(JobStatus.REPAIRED);
    var none = new WorkflowInvalidation(List.of());
    var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.REPAIR,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "repair");
    var repair = new JobWorkflowPersistence.RepairDecision(cursor, WorkflowExecution.RepairDecision.REPAIR_DONE,
        "issuer", "subject", "fixed");
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.REPAIRED, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), none, null, cursor),
        new JobWorkflowPersistence.Event(3, "REVIEW", List.of(), none, review),
        new JobWorkflowPersistence.Event(4, "REPAIR_DECISION", List.of(), none, null, null, false, null, null, repair)));
  }

  @Test
  void repairedTerminationAllowsUnassignedOperatorAndTechnicianWithoutReassignment() {
    repairedHistory();
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    for (var role : List.of("operator", "technician")) {
      user.setRoles(Set.of(role));
      job.setStatus(JobStatus.REPAIRED);
      orchestrator.terminate(id, 0, cursor, "cannot continue");
      assertEquals(JobStatus.TERMINATED, job.getStatus());
      assertEquals(99L, job.getOperatorId());
    }
    verify(service.runtime, times(2)).writeTermination(id, 1L, 0L, snapshot, WorkflowLifecycle.TERMINATED,
        cursor, new JobWorkflowPersistence.Termination(cursor, "issuer", "subject", "cannot continue"));
    verify(service.audit, times(2)).appendHuman(eq(job), eq(user), eq("WORKFLOW_TERMINATED"), contains("cannot continue"));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.TERMINATED, cursor, 0)));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.terminate(id, 0, cursor, "again"));
    verify(service.runtime, times(2)).writeTermination(any(), anyLong(), anyLong(), any(), any(), any(), any());
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void repairedTerminationRejectsInvalidAndForeignRequestsWithoutChanges() {
    repairedHistory();
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(id, 0, cursor, " "));
    assertThrows(OptimisticLockException.class, () -> orchestrator.terminate(id, 1, cursor, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.terminate(id, 0, new WorkflowCursor("s", "wrong"), "reason"));
    user.getOrganization().setId(9L);
    when(service.jobs.lock(id, 9)).thenReturn(Optional.of(job));
    assertThrows(ForbiddenException.class, () -> orchestrator.terminate(id, 0, cursor, "reason"));
    assertEquals(JobStatus.REPAIRED, job.getStatus());
    assertEquals(99L, job.getOperatorId());
    verify(service.runtime, never()).writeTermination(any(), anyLong(), anyLong(), any(), any(), any(), any());
    verify(service.jobs, never()).flush();
    verifyNoInteractions(service.audit, orchestrator.recorder);
  }

  @Test
  void undoRequiresAuthorizedSameOrganizationAndCurrentRevision() {
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(ForbiddenException.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.UNDO));
    user.setRoles(Set.of("technician"));
    assertThrows(OptimisticLockException.class, () -> orchestrator.command(id, 1, cursor, WorkflowExecution.Command.UNDO));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.UNDO));
    user.setRoles(Set.of("administrator"));
    user.getOrganization().setId(9L);
    when(service.jobs.lock(id, 9)).thenReturn(Optional.of(job));
    assertThrows(ForbiddenException.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.UNDO));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
    verifyNoInteractions(service.audit, orchestrator.recorder);
  }

  @Test
  void undoCompletedInvalidatesLastAnswerAndAttributesAudit() {
    user.setRoles(Set.of("technician"));
    job.setStatus(JobStatus.COMPLETED);
    var none = new WorkflowInvalidation(List.of());
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.COMPLETED, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.PASS)), none)));
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.command(id, 0, new WorkflowCursor("s", "wrong"), WorkflowExecution.Command.UNDO));
    orchestrator.command(id, 0, cursor, WorkflowExecution.Command.UNDO);
    assertEquals(JobStatus.ON_HOLD, job.getStatus());
    verify(service.runtime).write(id, 1L, 0L, snapshot, WorkflowLifecycle.ON_HOLD, cursor,
        "UNDO", List.of(), new WorkflowInvalidation(List.of(cursor)));
    verify(service.audit).appendHuman(eq(job), eq(user), eq("WORKFLOW_UNDO"), contains("COMPLETED"));
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void undoReviewedScrapWithoutAnAnswerKeepsHistoryAndAllowsSupervisor() {
    user.setRoles(Set.of("supervisor"));
    job.setStatus(JobStatus.SCRAPPED);
    var none = new WorkflowInvalidation(List.of());
    var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.SCRAP_DEVICE,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "checked");
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.SCRAPPED, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), none, null, cursor),
        new JobWorkflowPersistence.Event(3, "REVIEW", List.of(), none, review)));
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.command(id, 0, cursor, WorkflowExecution.Command.UNDO);
    assertEquals(JobStatus.ON_HOLD, job.getStatus());
    verify(service.runtime).write(id, 1L, 0L, snapshot, WorkflowLifecycle.ON_HOLD, cursor,
        "UNDO", List.of(), none);
    verify(service.audit).appendHuman(eq(job), eq(user), eq("WORKFLOW_UNDO"), contains("SCRAPPED"));
  }

  @Test
  void goBackRejectsFirstRuleWithoutRecordingFailure() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(OptimisticLockException.class,
        () -> orchestrator.command(id, 1, cursor, WorkflowExecution.Command.GO_BACK));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.GO_BACK));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
    verifyNoInteractions(orchestrator.recorder, service.audit);
  }

  @Test
  void holdAndResumeUseCorrectLifecycleAndReassignOperator() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.command(id, 0, cursor, WorkflowExecution.Command.HOLD);
    assertEquals(JobStatus.ON_HOLD, job.getStatus());
    verify(service.runtime).write(id, 1L, 0L, snapshot, WorkflowLifecycle.ON_HOLD, cursor,
        "HOLD", List.of(), new WorkflowInvalidation(List.of()));
    verify(service.audit).appendHuman(eq(job), eq(user), eq("WORKFLOW_HOLD"), anyString());

    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.ON_HOLD, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "HOLD", List.of(), new WorkflowInvalidation(List.of()), null, cursor)));
    orchestrator.command(id, 0, cursor, WorkflowExecution.Command.RESUME);
    assertEquals(JobStatus.IN_PROGRESS, job.getStatus());
    assertEquals(user.getId(), job.getOperatorId());
    assertEquals(1L, job.getOrganizationId());
    verify(service.runtime).write(id, 1L, 0L, snapshot, WorkflowLifecycle.IN_PROGRESS, cursor,
        "RESUME", List.of(), new WorkflowInvalidation(List.of()));
    verify(service.audit).appendHuman(eq(job), eq(user), eq("WORKFLOW_RESUME"), anyString());
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void resumeSafetyCheckInvalidatesAnsweredRulesAndResetsCursor() throws Exception {
    var safetySnapshot = snapshot.replace("INSPECTION\",\"rules\":[", "SAFETY_CHECK\",\"rules\":[{\"ruleId\":\"first\",\"type\":\"INSPECTION_POINT\",\"displayName\":\"First\",\"weight\":0},");
    var first = new WorkflowCursor("s", "first");
    var payload = new ConfigurationPayload(); payload.setPayload(safetySnapshot); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    job.setStatus(JobStatus.ON_HOLD);
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(new JobWorkflowPersistence.State(safetySnapshot, WorkflowLifecycle.ON_HOLD, cursor, 0)));
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start,
        new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(first, WorkflowOutcome.Answer.PASS)), new WorkflowInvalidation(List.of())),
        new JobWorkflowPersistence.Event(3, "HOLD", List.of(), new WorkflowInvalidation(List.of()), null, cursor)));
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    orchestrator.command(id, 0, cursor, WorkflowExecution.Command.RESUME);
    assertEquals(service.json.writeValueAsString(first), job.getCursor());
    verify(service.runtime).write(id, 1L, 0L, safetySnapshot, WorkflowLifecycle.IN_PROGRESS, first,
        "RESUME", List.of(), new WorkflowInvalidation(List.of(first)));
    var adapter = new nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration(
        service.json.readValue(safetySnapshot, nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.class));
    var history = List.of(start,
        new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(first, WorkflowOutcome.Answer.PASS)), new WorkflowInvalidation(List.of())),
        new JobWorkflowPersistence.Event(3, "HOLD", List.of(), new WorkflowInvalidation(List.of()), null, cursor),
        new JobWorkflowPersistence.Event(4, "RESUME", List.of(), new WorkflowInvalidation(List.of(first)), null, cursor));
    var replay = JobWorkflowPersistence.replay(adapter, history,
        new JobWorkflowPersistence.State(safetySnapshot, WorkflowLifecycle.IN_PROGRESS, first, 1));
    assertTrue(replay.outcomes().getFirst().isEmpty());
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void holdAndResumeRejectStaleAndUnauthorizedRequestsWithoutFailureRecording() {
    var orchestrator = new JobWorkflowAnswerOrchestrator(); orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(OptimisticLockException.class, () -> orchestrator.command(id, 1, cursor, WorkflowExecution.Command.HOLD));
    assertThrows(OptimisticLockException.class, () -> orchestrator.command(id, 1, cursor, WorkflowExecution.Command.RESUME));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.command(id, 0, new WorkflowCursor("s", "other"), WorkflowExecution.Command.HOLD));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.RESUME));
    job.setOperator(nl.saxion.e6.recondition.JobFixtures.user(99));
    assertThrows(ForbiddenException.class, () -> orchestrator.command(id, 0, cursor, WorkflowExecution.Command.HOLD));
    verify(service.runtime, never()).write(any(), anyLong(), anyLong(), any(), any(), any(), any(), anyList(), any());
    verifyNoInteractions(orchestrator.recorder, service.audit);
  }

  @Test
  void safetyGateFailureWithScrapOnFailureDirectlyScrapsAndSurfacesHandlingInstructions() {
    var safetySnapshot = snapshot.replace("INSPECTION_POINT", "SAFETY_GATE")
        .replace("\"weight\":0", "\"weight\":0,\"hazardousAnswer\":\"YES\",\"scrapOnFailure\":true,\"handlingInstructions\":\"Use safety box\"");
    var payload = new ConfigurationPayload(); payload.setPayload(safetySnapshot); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));
    when(service.runtime.readState(id, 1)).thenReturn(
        Optional.of(new JobWorkflowPersistence.State(safetySnapshot, WorkflowLifecycle.IN_PROGRESS, cursor, 0)),
        Optional.of(new JobWorkflowPersistence.State(safetySnapshot, WorkflowLifecycle.SCRAPPED, cursor, 1)));
    var none = new WorkflowInvalidation(List.of());
    var answerEvent = new JobWorkflowPersistence.Event(2, "ANSWER",
        List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.FAIL)), none);
    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(start), List.of(start, answerEvent));

    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var result = orchestrator.answer(id, 0, cursor, WorkflowOutcome.Answer.FAIL);

    assertEquals(JobStatus.SCRAPPED, job.getStatus());
    assertEquals("Use safety box", result.handlingInstructions());
  }

  @Test
  void reviewResumeAfterSectionScoreFailureResetsCursorToFirstScoredRuleAndInvalidatesOutcomes() throws Exception {
    var rules = List.of(
        new WorkflowSnapshot.Rule("gate", nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE, "Gate", "", BigDecimal.ZERO, WorkflowSnapshot.HazardousAnswer.YES, WorkflowSnapshot.EscalationPriority.NORMAL),
        new WorkflowSnapshot.Rule("scored-1", nl.saxion.e6.recondition.domain.RuleType.INSPECTION_POINT, "Rule 1", "", BigDecimal.valueOf(5), null, null),
        new WorkflowSnapshot.Rule("scored-2", nl.saxion.e6.recondition.domain.RuleType.INSPECTION_POINT, "Rule 2", "", BigDecimal.valueOf(5), null, null));
    var section = new WorkflowSnapshot.Section("section-1", "section-1", "Section 1", nl.saxion.e6.recondition.domain.WorkflowPhaseType.INSPECTION, rules, BigDecimal.valueOf(5), BigDecimal.valueOf(8), false);
    var snapshotObj = new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1, nl.saxion.e6.recondition.domain.ConfigVersionStateType.PUBLISHED, new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", nl.saxion.e6.recondition.domain.ConfigSetScopeType.ORGANIZATION))), List.of(section), java.util.Map.of(), false, false);
    var scoredSnapshot = service.json.writeValueAsString(snapshotObj);
    var payload = new ConfigurationPayload(); payload.setPayload(scoredSnapshot); payload.setSchemaVersion("workflow-snapshot/3");
    when(service.payloads.find(4L)).thenReturn(Optional.of(payload));

    var gateCursor = new WorkflowCursor("section-1", "gate");
    var rule1Cursor = new WorkflowCursor("section-1", "scored-1");
    var rule2Cursor = new WorkflowCursor("section-1", "scored-2");
    var startEvent = new JobWorkflowPersistence.Event(1, "START", List.of(), new WorkflowInvalidation(List.of()));
    var ans1 = new JobWorkflowPersistence.Event(2, "ANSWER", List.of(new WorkflowOutcome(gateCursor, WorkflowOutcome.Answer.PASS)), new WorkflowInvalidation(List.of()));
    var ans2 = new JobWorkflowPersistence.Event(3, "ANSWER", List.of(new WorkflowOutcome(rule1Cursor, WorkflowOutcome.Answer.PASS)), new WorkflowInvalidation(List.of()));
    var ans3 = new JobWorkflowPersistence.Event(4, "ANSWER", List.of(new WorkflowOutcome(rule2Cursor, WorkflowOutcome.Answer.FAIL)), new WorkflowInvalidation(List.of()));

    when(service.runtime.readEvents(id, 1)).thenReturn(List.of(startEvent, ans1, ans2, ans3));
    when(service.runtime.readState(id, 1)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(scoredSnapshot, WorkflowLifecycle.ESCALATED, rule2Cursor, 0)));

    user.setRoles(Set.of("technician"));
    job.setStatus(JobStatus.ESCALATED);
    job.setCursor("{\"occurrenceId\":\"section-1\",\"ruleId\":\"scored-2\"}");
    job.setEscalationContext("NORMAL");

    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);

    orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "retry section scoring");

    verify(service.runtime).write(eq(id), eq(1L), eq(0L), eq(scoredSnapshot), eq(WorkflowLifecycle.ON_HOLD),
        eq(rule1Cursor), eq("REVIEW"), eq(List.of()),
        argThat((WorkflowInvalidation inv) -> inv.rules().equals(List.of(rule1Cursor, rule2Cursor))), any());
  }
}