package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.OptimisticLockException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAvailability;
import nl.saxion.e6.recondition.api.v1.model.WorkflowCommandRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobState;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRuleCursor;
import nl.saxion.e6.recondition.api.v1.model.WorkflowStartRequest;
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
  void listsJobsWithoutFeatureConfiguration() {
    when(service.list(0, 25)).thenReturn(List.of());
    assertEquals(200, resource.listWorkflowJobs(null, null).getStatus());
    verify(service).list(0, 25);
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
    assertThrows(BadRequestException.class, () -> resource.listWorkflowJobs(0, 101));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest()));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial")));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("bad token")));
    assertThrows(BadRequestException.class, () -> resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("a".repeat(129))));
    assertThrows(BadRequestException.class, () -> resource.getWorkflowJob("invalid"));
    assertThrows(BadRequestException.class, () -> resource.answerWorkflowJob(UUID.randomUUID().toString(), new WorkflowAnswerRequest()));
    verifyNoInteractions(service, answers);
  }

  @Test
  void mapsPersistedStateAndHistoryAndReportsStaleRevision() throws Exception {
    UUID id = UUID.randomUUID();
    var cursor = new WorkflowCursor("section", "rule");
    var result = new JobWorkflowApplicationService.Result(id,
        new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.IN_PROGRESS, cursor, 4),
        List.of(new JobWorkflowPersistence.Event(7, "ANSWER", List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.PASS)),
            new WorkflowInvalidation(List.of()))), null);
    when(service.read(id)).thenReturn(result);
    when(service.start(1L, "serial", "token")).thenReturn(result);
    assertEquals(201, resource.startWorkflowJob(new WorkflowStartRequest().deviceTypeId(1L).deviceIdentifier("serial").idempotencyToken("token")).getStatus());
    var response = (WorkflowJobState) resource.getWorkflowJob(id.toString()).getEntity();
    assertEquals(4, response.getRevision());
    assertEquals("snapshot", response.getSnapshot());
    assertEquals("section", response.getCursor().getOccurrenceId());
    assertEquals("PASS", response.getHistory().getFirst().getOutcomes().getFirst().getAnswer().name());
    var request = new WorkflowAnswerRequest().revision(4L)
        .cursor(new WorkflowRuleCursor().occurrenceId("section").ruleId("rule"))
        .answer(WorkflowAnswerRequest.AnswerEnum.FAIL);
    when(answers.answer(id, 4, cursor, WorkflowOutcome.Answer.FAIL)).thenReturn(result).thenThrow(new OptimisticLockException());
    var answered = (WorkflowJobState) resource.answerWorkflowJob(id.toString(), request).getEntity();
    assertEquals(result.state().revision(), answered.getRevision());
    assertEquals(409, resource.answerWorkflowJob(id.toString(), request).getStatus());
  }

  @Test
  void commandsDelegateAndExposePriorityOnSubmissionAndReload() {
    UUID id = UUID.randomUUID();
    var cursor = new WorkflowCursor("section", "rule");
    for (var command : WorkflowCommandRequest.CommandEnum.values()) {
      var priority = command == WorkflowCommandRequest.CommandEnum.HELP
          ? WorkflowExecution.Priority.URGENT : WorkflowExecution.Priority.NORMAL;
      var result = new JobWorkflowApplicationService.Result(id,
          new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.ESCALATED, cursor, 5),
          List.of(), null, priority);
      var request = new WorkflowCommandRequest().revision(4L)
          .cursor(new WorkflowRuleCursor().occurrenceId("section").ruleId("rule")).command(command);
      when(answers.command(id, 4, cursor, WorkflowExecution.Command.valueOf(command.name()))).thenReturn(result);
      when(service.read(id)).thenReturn(result);
      var response = resource.commandWorkflowJob(id.toString(), request);
      assertEquals(200, response.getStatus());
      var state = (WorkflowJobState) response.getEntity();
      assertEquals(priority.name(), state.getEscalationPriority().name());
      assertNull(state.getSafetyEscalationPriority());
      assertEquals(priority.name(), ((WorkflowJobState) resource.getWorkflowJob(id.toString()).getEntity())
          .getEscalationPriority().name());
    }
  }

  @Test
  void commandValidationAndExpectedFailures() {
    UUID id = UUID.randomUUID();
    var cursor = new WorkflowCursor("section", "rule");
    var validCursor = new WorkflowRuleCursor().occurrenceId("section").ruleId("rule");
    var valid = new WorkflowCommandRequest().revision(4L).cursor(validCursor)
        .command(WorkflowCommandRequest.CommandEnum.HELP);
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob("bad", valid));
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id.toString(), null));
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id.toString(), new WorkflowCommandRequest()));
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id.toString(),
        new WorkflowCommandRequest().revision(-1L).cursor(validCursor).command(WorkflowCommandRequest.CommandEnum.HELP)));
    assertThrows(BadRequestException.class, () -> resource.commandWorkflowJob(id.toString(),
        new WorkflowCommandRequest().revision(4L).cursor(new WorkflowRuleCursor().occurrenceId(" ").ruleId("rule"))
            .command(WorkflowCommandRequest.CommandEnum.HELP)));
    verifyNoInteractions(answers);
    when(answers.command(id, 4, cursor, WorkflowExecution.Command.HELP))
        .thenThrow(new OptimisticLockException()).thenThrow(new JobWorkflowAnswerOrchestrator.Rejected("invalid state"))
        .thenThrow(new ForbiddenException());
    assertEquals(409, resource.commandWorkflowJob(id.toString(), valid).getStatus());
    assertEquals(409, resource.commandWorkflowJob(id.toString(), valid).getStatus());
    assertThrows(ForbiddenException.class, () -> resource.commandWorkflowJob(id.toString(), valid));
  }
}