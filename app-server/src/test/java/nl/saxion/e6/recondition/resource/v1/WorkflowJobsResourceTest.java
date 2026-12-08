package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.OptimisticLockException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerPreview;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerPreviewRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAvailability;
import nl.saxion.e6.recondition.api.v1.model.WorkflowCommandRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceRequirements;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceResolution;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobState;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobSummary;
import nl.saxion.e6.recondition.api.v1.model.WorkflowReviewRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRepairRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRuleCursor;
import nl.saxion.e6.recondition.api.v1.model.WorkflowStartRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowTechnician;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.service.JobWorkflowAnswerOrchestrator;
import nl.saxion.e6.recondition.service.JobWorkflowApplicationService;
import nl.saxion.e6.recondition.service.JobWorkflowPersistence;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkflowJobsResourceTest {
  WorkflowJobsResource resource;
  JobWorkflowApplicationService service;
  JobWorkflowAnswerOrchestrator answers;

  @BeforeEach
  void setup() {
    resource = new WorkflowJobsResource();
    resource.service = service = mock(JobWorkflowApplicationService.class);
    resource.answers = answers = mock(JobWorkflowAnswerOrchestrator.class);
  }

  @Test
  void malformedAndOverflowingJobPathsAreRejectedBeforeDelegation() throws Exception {
    // RESTEasy is a runtime-only dependency in this project.
    var dispatcherType = Class.forName("org.jboss.resteasy.spi.Dispatcher");
    var registryType = Class.forName("org.jboss.resteasy.spi.Registry");
    var requestType = Class.forName("org.jboss.resteasy.mock.MockHttpRequest");
    var responseType = Class.forName("org.jboss.resteasy.mock.MockHttpResponse");
    var dispatcher = Class.forName("org.jboss.resteasy.mock.MockDispatcherFactory")
        .getMethod("createDispatcher").invoke(null);
    var registry = dispatcherType.getMethod("getRegistry").invoke(dispatcher);
    registryType.getMethod("addSingletonResource", Object.class).invoke(registry, resource);
    var invoke = dispatcherType.getMethod("invoke", Class.forName("org.jboss.resteasy.spi.HttpRequest"),
        Class.forName("org.jboss.resteasy.spi.HttpResponse"));
    for (var id : List.of("invalid", "9223372036854775808", "-9223372036854775809")) {
      for (var method : List.of("GET", "POST")) {
        var path = "/workflow-jobs/" + id + (method.equals("POST") ? "/answers" : "");
        var request = requestType.getMethod("create", String.class, String.class).invoke(null, method, path);
        if (method.equals("POST")) requestType.getMethod("contentType", String.class).invoke(request, "application/json");
        var response = responseType.getConstructor().newInstance();
        invoke.invoke(dispatcher, request, response);
        assertEquals(404, responseType.getMethod("getStatus").invoke(response), method + " " + path);
      }
    }
    verifyNoInteractions(service, answers);
    when(service.read(42L)).thenThrow(new ForbiddenException());
    var validGet = requestType.getMethod("create", String.class, String.class)
        .invoke(null, "GET", "/workflow-jobs/42");
    var getResponse = responseType.getConstructor().newInstance();
    invoke.invoke(dispatcher, validGet, getResponse);
    assertEquals(403, responseType.getMethod("getStatus").invoke(getResponse));
    verify(service).read(42L);
    var validPost = requestType.getMethod("create", String.class, String.class)
        .invoke(null, "POST", "/workflow-jobs/42/answers");
    requestType.getMethod("contentType", String.class).invoke(validPost, "application/json");
    var postResponse = responseType.getConstructor().newInstance();
    invoke.invoke(dispatcher, validPost, postResponse);
    assertNotEquals(404, responseType.getMethod("getStatus").invoke(postResponse));
  }

  @Test
  void repairDecisionValidatesAndReportsConflicts() {
    var id = 42L;
    var request = new WorkflowRepairRequest().revision(2L)
        .decision(WorkflowRepairRequest.DecisionEnum.COMPLETE).justification("fixed");
    assertThrows(BadRequestException.class, () -> resource.decideWorkflowRepair(id, null));
    assertThrows(BadRequestException.class, () -> resource.decideWorkflowRepair(id,
        new WorkflowRepairRequest().revision(2L).decision(WorkflowRepairRequest.DecisionEnum.COMPLETE).justification(" ")));
    when(answers.repairDecision(eq(id), eq(2L), eq(WorkflowExecution.RepairDecision.COMPLETE), eq("fixed"), any()))
        .thenThrow(new OptimisticLockException());
    assertEquals(409, resource.decideWorkflowRepair(id, request).getStatus());
  }

  @Test
  void evidenceRequirementsMapAndResolutionValidation() {
    var id = 42L;
    var photo = UUID.randomUUID();
    when(service.evidenceRequirements(id)).thenReturn(new JobWorkflowApplicationService.EvidenceRequirements(
        3, List.of(new JobWorkflowApplicationService.EvidenceRequirement(7, 9, EvidenceContext.DEFECT,
            new WorkflowCursor("s", "r"), "SCRAPPED")), true, false,
        WorkflowExecution.Status.SCRAPPED, WorkflowExecution.Decision.SCRAP_DEVICE));
    var body = (WorkflowEvidenceRequirements) resource.getWorkflowEvidenceRequirements(id).getEntity();
    assertEquals(3L, body.getRevision());
    assertTrue(body.getCanAttach());
    assertFalse(body.getCanWaive());
    assertEquals(7L, body.getRequirements().getFirst().getId());
    assertEquals("r", body.getRequirements().getFirst().getCursor().getRuleId());
    assertEquals(WorkflowEvidenceRequirements.PendingDispositionEnum.SCRAPPED, body.getPendingDisposition());
    assertEquals(WorkflowEvidenceRequirements.PendingDecisionEnum.SCRAP_DEVICE, body.getPendingDecision());
    var attach = new WorkflowEvidenceResolution().revision(3L).idempotencyToken("token").evidenceId(photo);
    when(service.resolveEvidence(id, 3, 7, "token", photo, null))
        .thenThrow(new JobWorkflowAnswerOrchestrator.Rejected("invalid evidence"));
    assertEquals(409, resource.resolveWorkflowEvidence(id, 7L, attach).getStatus());
    var waive = new WorkflowEvidenceResolution().revision(3L).idempotencyToken("token").reason("reason");
    when(service.resolveEvidence(id, 3, 7, "token", null, "reason")).thenThrow(new ForbiddenException());
    assertThrows(ForbiddenException.class, () -> resource.resolveWorkflowEvidence(id, 7L, waive));
    assertThrows(BadRequestException.class, () -> resource.resolveWorkflowEvidence(id, 7L,
        new WorkflowEvidenceResolution().revision(3L).idempotencyToken("token")));
    assertThrows(BadRequestException.class, () -> resource.resolveWorkflowEvidence(id, 7L,
        new WorkflowEvidenceResolution().revision(3L).idempotencyToken("token").evidenceId(photo).reason("reason")));
  }

  @Test
  void previewValidatesAndMapsConflictsWithoutCallingOrchestrator() {
    var id = 42L;
    var cursor = new WorkflowCursor("s", "r");
    var request = new WorkflowAnswerPreviewRequest().revision(0L)
        .cursor(new WorkflowRuleCursor().occurrenceId("s").ruleId("r"))
        .answer(WorkflowAnswerPreviewRequest.AnswerEnum.PASS);
    assertThrows(BadRequestException.class, () -> resource.previewWorkflowAnswer(id, null));
    when(service.previewAnswer(id, 0, cursor, WorkflowOutcome.Answer.PASS))
        .thenReturn(new JobWorkflowApplicationService.AnswerPreview(0, WorkflowExecution.Status.SCRAPPED))
        .thenThrow(new OptimisticLockException()).thenThrow(new ForbiddenException());
    var response = resource.previewWorkflowAnswer(id, request);
    assertEquals(200, response.getStatus());
    assertEquals(WorkflowAnswerPreview.DispositionEnum.SCRAPPED, ((WorkflowAnswerPreview) response.getEntity()).getDisposition());
    assertEquals(409, resource.previewWorkflowAnswer(id, request).getStatus());
    assertThrows(ForbiddenException.class, () -> resource.previewWorkflowAnswer(id, request));
    verifyNoInteractions(answers);
  }

  @Test
  void forwardsEvidenceReferencesAndReportsRejectedAssociations() throws Exception {
    var photo = UUID.randomUUID();
    var id = 42L;
    var job = id;
    var cursor = new WorkflowRuleCursor().occurrenceId("occurrence").ruleId("rule");
    var domainCursor = new WorkflowCursor("occurrence", "rule");
    var rejected = new JobWorkflowAnswerOrchestrator.Rejected("invalid evidence");
    when(service.start(1L, "serial", "token", Set.of(photo))).thenThrow(rejected);
    when(answers.answer(eq(id), eq(0L), eq(domainCursor), any(), any(), any())).thenThrow(rejected);
    when(answers.review(eq(id), eq(0L), any(), eq("reason"), eq(Set.of(photo)))).thenThrow(rejected);
    assertEquals(409, resource.startWorkflowJob(
        new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("token")
            .intakeEvidenceIds(Set.of(photo))).getStatus());
    assertEquals(409, resource.answerWorkflowJob(job,
        new WorkflowAnswerRequest().revision(0L).cursor(cursor).answer(WorkflowAnswerRequest.AnswerEnum.FAIL)
            .defectEvidenceIds(Set.of(photo))).getStatus());
    assertEquals(409, resource.answerWorkflowJob(job,
        new WorkflowAnswerRequest().revision(0L).cursor(cursor).answer(WorkflowAnswerRequest.AnswerEnum.PASS)
            .finalEvidenceIds(Set.of(photo))).getStatus());
    assertEquals(409, resource.reviewWorkflowJob(job,
        new WorkflowReviewRequest().revision(0L).decision(WorkflowReviewRequest.DecisionEnum.SCRAP_DEVICE)
            .justification("reason").finalEvidenceIds(Set.of(photo))).getStatus());
    verify(service).start(1L, "serial", "token", Set.of(photo));
    verify(answers).answer(id, 0, domainCursor, WorkflowOutcome.Answer.FAIL, Set.of(photo), Set.of());
    verify(answers).answer(id, 0, domainCursor, WorkflowOutcome.Answer.PASS, Set.of(), Set.of(photo));
    verify(answers).review(id, 0, WorkflowExecution.Decision.SCRAP_DEVICE, "reason", Set.of(photo));
  }

  @Test
  void technicianLookupMapsOnlyDisplayNamesAndPropagatesFailures() {
    var id = 42L;
    var user = new User(); user.setDisplayName("Name");
    when(service.technicians(id)).thenReturn(List.of(user), List.of()).thenThrow(new ForbiddenException());
    var response = resource.getWorkflowTechnicians(id);
    assertEquals(200, response.getStatus());
    assertEquals("Name", ((WorkflowTechnician) ((List<?>) response.getEntity()).getFirst()).getDisplayName());
    assertEquals(List.of(), resource.getWorkflowTechnicians(id).getEntity());
    assertThrows(ForbiddenException.class, () -> resource.getWorkflowTechnicians(id));
    verify(service, times(3)).technicians(id);
  }

  @Test
  void listsJobsWithoutFeatureConfiguration() {
    when(service.list(0, 25)).thenReturn(List.of());
    assertEquals(200, resource.listWorkflowJobs(null, null).getStatus());
    verify(service).list(0, 25);
  }

  @Test
  void listingMapsSummariesAndForwardsPaginationAndAuthorization() {
    var id = 42L;
    var created = OffsetDateTime.parse("2025-01-01T12:00:00Z");
    var job = nl.saxion.e6.recondition.JobFixtures.job(id, 1, 3, 2, 4, "IN_PROGRESS", created);
    when(service.list(5, 2)).thenReturn(List.of(job)).thenThrow(new ForbiddenException());
    var response = resource.listWorkflowJobs(5, 2);
    assertEquals(200, response.getStatus());
    var summaries = (List<?>) response.getEntity();
    assertEquals(1, summaries.size());
    var summary = (WorkflowJobSummary) summaries.getFirst();
    assertEquals(id, summary.getJobId());
    assertEquals("IN_PROGRESS", summary.getStatus());
    assertEquals(created, summary.getCreatedAt());
    assertThrows(ForbiddenException.class, () -> resource.listWorkflowJobs(5, 2));
    verify(service, times(2)).list(5, 2);
  }

  @Test
  void availabilityDelegatesAndReturnsBoolean() {
    when(service.available(1L)).thenReturn(true, false);
    assertTrue(((WorkflowAvailability) resource.getWorkflowAvailability(1L).getEntity()).getAvailable());
    assertFalse(((WorkflowAvailability) resource.getWorkflowAvailability(1L).getEntity()).getAvailable());
    verify(service, times(2)).available(1L);
  }


  @Test
  void validatesRequestsBeforeDelegating() {
    assertThrows(BadRequestException.class, () -> resource.listWorkflowJobs(-1, 25));
    assertThrows(BadRequestException.class, () -> resource.listWorkflowJobs(0, 0));
    assertThrows(BadRequestException.class, () -> resource.listWorkflowJobs(0, 101));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest()));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceIdentifier("serial").idempotencyToken("token")));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(0L).deviceIdentifier("serial").idempotencyToken("token")));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(-1L).deviceIdentifier("serial").idempotencyToken("token")));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial")));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("bad token")));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("a".repeat(129))));
    assertThrows(BadRequestException.class, () -> resource.answerWorkflowJob(42L, new WorkflowAnswerRequest()));
    verifyNoInteractions(service, answers);
  }

  @Test
  void availabilityDoesNotGuaranteeStartWhenSelectionChanges() throws Exception {
    when(service.available(1L)).thenReturn(true, false);
    when(service.start(1L, "serial", "token"))
        .thenThrow(new nl.saxion.e6.recondition.exceptions.NotFoundException("No applicable configuration found"));
    assertTrue(((WorkflowAvailability) resource.getWorkflowAvailability(1L).getEntity()).getAvailable());
    var request = new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("token");
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> resource.startWorkflowJob(request));
    assertFalse(((WorkflowAvailability) resource.getWorkflowAvailability(1L).getEntity()).getAvailable());
    verify(service).start(1L, "serial", "token");
  }

  @Test
  void mapsPersistedStateAndHistoryAndReportsStaleRevision() throws Exception {
    Long id = 9007199254740991L;
    var cursor = new WorkflowCursor("section", "rule");
    var result = new JobWorkflowApplicationService.Result(id, 42L,
        new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.IN_PROGRESS, cursor, 4),
        List.of(new JobWorkflowPersistence.Event(7, "ANSWER", List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.PASS)),
            new WorkflowInvalidation(List.of()))), null);
    when(service.read(id)).thenReturn(result);
    when(service.start(1L, "serial", "token")).thenReturn(result);
    var started = resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("token"));
    assertEquals(201, started.getStatus());
    assertEquals(42L, ((WorkflowJobState) started.getEntity()).getConfigurationPayloadId());
    var response = (WorkflowJobState) resource.getWorkflowJob(id).getEntity();
    assertEquals(id, response.getJobId());
    assertEquals(4, response.getRevision());
    assertEquals(42L, response.getConfigurationPayloadId());
    var json = new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(response);
    assertTrue(json.get("jobId").isIntegralNumber());
    assertEquals(id.longValue(), json.get("jobId").longValue());
    assertEquals(42L, json.get("configurationPayloadId").longValue());
    assertFalse(json.has("snapshot"));
    assertEquals("section", response.getCursor().getOccurrenceId());
    assertEquals("PASS", response.getHistory().getFirst().getOutcomes().getFirst().getAnswer().name());
    var request = new WorkflowAnswerRequest().revision(4L)
        .cursor(new WorkflowRuleCursor().occurrenceId("section").ruleId("rule"))
        .answer(WorkflowAnswerRequest.AnswerEnum.FAIL);
    when(answers.answer(id, 4, cursor, WorkflowOutcome.Answer.FAIL)).thenReturn(result).thenThrow(new OptimisticLockException());
    var answered = (WorkflowJobState) resource.answerWorkflowJob(id, request).getEntity();
    assertEquals(result.state().revision(), answered.getRevision());
    assertEquals(42L, answered.getConfigurationPayloadId());
    assertEquals(409, resource.answerWorkflowJob(id, request).getStatus());
  }

  @Test
  void mapsStatusInstructionOnMutationAndRead() {
    Long id = 42L;
    var cursor = new WorkflowCursor("section", "rule");
    var result = new JobWorkflowApplicationService.Result(id, 42L,
        new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.ON_HOLD, cursor, 5),
        List.of(), null, null, "Pinned instruction");
    when(service.read(id)).thenReturn(result);
    when(answers.review(id, 4, WorkflowExecution.Decision.RESUME, "reason")).thenReturn(result);
    var request = new WorkflowReviewRequest().revision(4L).decision(WorkflowReviewRequest.DecisionEnum.RESUME)
        .justification("reason");
    assertEquals("Pinned instruction", ((WorkflowJobState) resource.reviewWorkflowJob(id, request).getEntity()).getStatusInstruction());
    assertEquals("Pinned instruction", ((WorkflowJobState) resource.getWorkflowJob(id).getEntity()).getStatusInstruction());
  }

  @Test
  void commandsDelegateAndExposePriorityOnSubmissionAndReload() {
    Long id = 42L;
    var cursor = new WorkflowCursor("section", "rule");
    for (var command : WorkflowCommandRequest.CommandEnum.values()) {
      if (command == WorkflowCommandRequest.CommandEnum.TERMINATE) continue;
      var priority = command == WorkflowCommandRequest.CommandEnum.HELP
          ? WorkflowExecution.Priority.URGENT : WorkflowExecution.Priority.NORMAL;
      var result = new JobWorkflowApplicationService.Result(id, 42L,
          new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.ESCALATED, cursor, 5),
          List.of(), null, priority);
      var request = new WorkflowCommandRequest().revision(4L)
          .cursor(new WorkflowRuleCursor().occurrenceId("section").ruleId("rule")).command(command);
      when(answers.command(id, 4, cursor, WorkflowExecution.Command.valueOf(command.name()))).thenReturn(result);
      when(service.read(id)).thenReturn(result);
      var response = resource.commandWorkflowJob(id, request);
      assertEquals(200, response.getStatus());
      var state = (WorkflowJobState) response.getEntity();
      assertEquals(42L, state.getConfigurationPayloadId());
      assertEquals(priority.name(), state.getEscalationPriority().name());
      assertNull(state.getSafetyEscalationPriority());
      assertEquals(priority.name(), ((WorkflowJobState) resource.getWorkflowJob(id).getEntity())
          .getEscalationPriority().name());
    }
  }

  @Test
  void terminationRequiresJustificationAndDelegatesWithConflictHandling() {
    Long id = 42L;
    var cursor = new WorkflowCursor("section", "rule");
    var request = new WorkflowCommandRequest().revision(4L)
        .cursor(new WorkflowRuleCursor().occurrenceId("section").ruleId("rule"))
        .command(WorkflowCommandRequest.CommandEnum.TERMINATE);
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id, request));
    request.justification(" \t");
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id, request));
    verifyNoInteractions(answers);
    request.justification("reason");
    var result = new JobWorkflowApplicationService.Result(id, 42L,
        new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.TERMINATED, cursor, 5), List.of(), null);
    when(answers.terminate(id, 4, cursor, "reason")).thenReturn(result)
        .thenThrow(new OptimisticLockException()).thenThrow(new JobWorkflowAnswerOrchestrator.Rejected("invalid state"))
        .thenThrow(new ForbiddenException());
    var response = resource.commandWorkflowJob(id, request);
    assertEquals(200, response.getStatus());
    assertEquals("TERMINATED", ((WorkflowJobState) response.getEntity()).getLifecycle());
    assertEquals(409, resource.commandWorkflowJob(id, request).getStatus());
    assertEquals(409, resource.commandWorkflowJob(id, request).getStatus());
    assertThrows(ForbiddenException.class, () -> resource.commandWorkflowJob(id, request));
  }

  @Test
  void commandValidationAndExpectedFailures() {
    Long id = 42L;
    var cursor = new WorkflowCursor("section", "rule");
    var validCursor = new WorkflowRuleCursor().occurrenceId("section").ruleId("rule");
    var valid = new WorkflowCommandRequest().revision(4L).cursor(validCursor)
        .command(WorkflowCommandRequest.CommandEnum.HELP);
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id, null));
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id, new WorkflowCommandRequest()));
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id,
        new WorkflowCommandRequest().revision(-1L).cursor(validCursor).command(WorkflowCommandRequest.CommandEnum.HELP)));
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id,
        new WorkflowCommandRequest().revision(4L).cursor(new WorkflowRuleCursor().occurrenceId(" ").ruleId("rule"))
            .command(WorkflowCommandRequest.CommandEnum.HELP)));
    verifyNoInteractions(answers);
    when(answers.command(id, 4, cursor, WorkflowExecution.Command.HELP))
        .thenThrow(new OptimisticLockException()).thenThrow(new JobWorkflowAnswerOrchestrator.Rejected("invalid state"))
        .thenThrow(new ForbiddenException());
    assertEquals(409, resource.commandWorkflowJob(id, valid).getStatus());
    assertEquals(409, resource.commandWorkflowJob(id, valid).getStatus());
    assertThrows(ForbiddenException.class, () -> resource.commandWorkflowJob(id, valid));
  }

  @Test
  void reviewDelegatesAllDecisionsAndExposesHistoryOnSubmissionAndReload() {
    Long id = 42L;
    var cursor = new WorkflowCursor("section", "rule");
    for (var decision : WorkflowReviewRequest.DecisionEnum.values()) {
      var review = new JobWorkflowPersistence.Review(cursor, WorkflowExecution.Decision.valueOf(decision.name()),
          WorkflowExecution.Priority.URGENT, "issuer", "subject", "reason");
      var result = new JobWorkflowApplicationService.Result(id, 42L,
          new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.ON_HOLD, cursor, 5),
          List.of(new JobWorkflowPersistence.Event(7, "REVIEW", List.of(), new WorkflowInvalidation(List.of()), review)), null);
      when(answers.review(id, 4, review.decision(), "reason")).thenReturn(result);
      when(service.read(id)).thenReturn(result);
      var request = new WorkflowReviewRequest().revision(4L).decision(decision).justification("reason");
      var response = resource.reviewWorkflowJob(id, request);
      assertEquals(200, response.getStatus());
      for (var state : List.of((WorkflowJobState) response.getEntity(),
          (WorkflowJobState) resource.getWorkflowJob(id).getEntity())) {
        var history = state.getHistory().getFirst().getReview();
        assertEquals(decision.name(), history.getDecision().name());
        assertEquals("URGENT", history.getPriority().name());
        assertEquals("section", history.getCursor().getOccurrenceId());
        assertEquals("rule", history.getCursor().getRuleId());
        assertEquals("issuer", history.getIssuer());
        assertEquals("subject", history.getSubject());
        assertEquals("reason", history.getJustification());
      }
    }
  }

  @Test
  void reviewValidationConflictsAndAuthorization() {
    Long id = 42L;
    var valid = new WorkflowReviewRequest().revision(4L).decision(WorkflowReviewRequest.DecisionEnum.RESUME)
        .justification("reason");
    assertThrows(BadRequestException.class, () -> resource.reviewWorkflowJob(id, null));
    assertThrows(BadRequestException.class, () -> resource.reviewWorkflowJob(id, new WorkflowReviewRequest()));
    assertThrows(BadRequestException.class, () -> resource.reviewWorkflowJob(id,
        new WorkflowReviewRequest().revision(-1L).decision(WorkflowReviewRequest.DecisionEnum.RESUME).justification("reason")));
    assertThrows(BadRequestException.class, () -> resource.reviewWorkflowJob(id,
        new WorkflowReviewRequest().revision(4L).decision(WorkflowReviewRequest.DecisionEnum.RESUME).justification(" \t")));
    verifyNoInteractions(answers);
    when(answers.review(id, 4, WorkflowExecution.Decision.RESUME, "reason"))
        .thenThrow(new OptimisticLockException()).thenThrow(new JobWorkflowAnswerOrchestrator.Rejected("invalid state"))
        .thenThrow(new ForbiddenException());
    assertEquals(409, resource.reviewWorkflowJob(id, valid).getStatus());
    assertEquals(409, resource.reviewWorkflowJob(id, valid).getStatus());
    assertThrows(ForbiddenException.class, () -> resource.reviewWorkflowJob(id, valid));
  }
}