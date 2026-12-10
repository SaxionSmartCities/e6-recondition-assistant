package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import org.junit.jupiter.api.Test;

class JobWorkflowAnswerOrchestratorTest {
  @Test
  void malformedInputIsRejectedWithoutInvokingServiceOrRecorder() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var cursor = new WorkflowCursor("section", "rule");
    var id = 1L;
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(null, 1, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, -1, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, 1, null, WorkflowOutcome.Answer.PASS));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, 1, cursor, null));

    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(null, 1, cursor, WorkflowOutcome.Answer.PASS, List.of(), List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, -1, cursor, WorkflowOutcome.Answer.PASS, List.of(), List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, 1, null, WorkflowOutcome.Answer.PASS, List.of(), List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, 1, cursor, null, List.of(), List.of()));

    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.command(null, 1, cursor, WorkflowExecution.Command.TECH_REVIEW));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.command(id, -1, cursor, WorkflowExecution.Command.TECH_REVIEW));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.command(id, 1, null, WorkflowExecution.Command.TECH_REVIEW));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.command(id, 1, cursor, null));

    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(null, 1, cursor, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(id, -1, cursor, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(id, 1, null, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(id, 1, cursor, null));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.terminate(id, 1, cursor, "   "));

    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(null, 1, WorkflowExecution.RepairDecision.REPAIR_DONE, "reason", List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(id, -1, WorkflowExecution.RepairDecision.REPAIR_DONE, "reason", List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(id, 1, null, "reason", List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(id, 1, WorkflowExecution.RepairDecision.REPAIR_DONE, null, List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.repairDecision(id, 1, WorkflowExecution.RepairDecision.REPAIR_DONE, "   ", List.of()));
    verifyNoInteractions(orchestrator.service, orchestrator.recorder);
  }

  @Test
  void recordsUnexpectedFailureAndPreservesOriginalWhenRecorderFails() throws Exception {
    var service = mock(JobWorkflowApplicationService.class);
    var recorder = mock(JobWorkflowFailureRecorder.class);
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = recorder;
    var failure = new IllegalStateException("original");
    var recordingFailure = new IllegalStateException("recording");
    when(service.answer(any(), anyLong(), any(), any(), any())).thenAnswer(call -> {
      ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
      throw failure;
    });
    doThrow(recordingFailure).when(recorder).record(any(), anyLong(), anyLong(), any(), any(), any());
    var id = 1L;
    var cursor = new WorkflowCursor("section", "rule");
    assertSame(failure, assertThrows(IllegalStateException.class,
        () -> orchestrator.answer(id, 4, cursor, WorkflowOutcome.Answer.PASS)));
    assertSame(recordingFailure, failure.getSuppressed()[0]);
    verify(recorder).record(id, 7, 4, "issuer", "subject", failure);
  }

  @Test
  void recordsCheckedCommitFailurePropagatedByInterceptor() throws Exception {
    var service = mock(JobWorkflowApplicationService.class);
    var recorder = mock(JobWorkflowFailureRecorder.class);
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = recorder;
    var failure = new jakarta.transaction.RollbackException("commit failed");
    when(service.answer(any(), anyLong(), any(), any(), any())).thenAnswer(call -> {
      ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
      throw failure;
    });
    var id = 1L;
    var thrown = assertThrows(RuntimeException.class, () -> orchestrator.answer(id, 4,
        new WorkflowCursor("section", "rule"), WorkflowOutcome.Answer.PASS));
    assertSame(failure, thrown.getCause());
    verify(recorder).record(id, 7, 4, "issuer", "subject", failure);
  }

  @Test
  void expectedAndUnauthorizedFailuresAreNotRecorded() {
    var service = mock(JobWorkflowApplicationService.class);
    var recorder = mock(JobWorkflowFailureRecorder.class);
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service;
    orchestrator.recorder = recorder;

    // Direct expected exceptions
    List<Exception> expectedExceptions = List.of(
        new JobWorkflowAnswerOrchestrator.Rejected("rejected"),
        new ForbiddenException("forbidden"),
        new NotFoundException("not found"),
        new SecurityException("unauthorized"),
        new OptimisticLockException("stale"),
        new PessimisticLockException("lock conflict"),
        new LockTimeoutException("timeout"),
        new RuntimeException("wrapped optimistic lock", new OptimisticLockException("stale inner")),
        new jakarta.persistence.RollbackException("rollback with lock", new PessimisticLockException("conflict"))
    );

    for (var expected : expectedExceptions) {
      reset(service, recorder);
      when(service.answer(any(), anyLong(), any(), any(), any())).thenAnswer(call -> {
        ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
        throw expected;
      });
      assertThrows(Throwable.class, () -> orchestrator.answer(1L, 1,
          new WorkflowCursor("section", "rule"), WorkflowOutcome.Answer.PASS));
      verifyNoInteractions(recorder);
    }

    // Unauthorized attempt (authorized was not called before failure)
    reset(service, recorder);
    when(service.answer(any(), anyLong(), any(), any(), any())).thenThrow(new IllegalStateException("unauthorized failure"));
    assertThrows(IllegalStateException.class, () -> orchestrator.answer(1L, 1,
        new WorkflowCursor("section", "rule"), WorkflowOutcome.Answer.PASS));
    verifyNoInteractions(recorder);
  }

  @Test
  void malformedReviewIsRejectedBeforeServiceOrFailureRecording() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = 1L;
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(null, 0, WorkflowExecution.Decision.RESUME, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, -1, WorkflowExecution.Decision.RESUME, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, null, "reason"));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, null));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "  "));

    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(null, 0, WorkflowExecution.Decision.RESUME, "reason", List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, -1, WorkflowExecution.Decision.RESUME, "reason", List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, null, "reason", List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, null, List.of()));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 0, WorkflowExecution.Decision.RESUME, "  ", List.of()));
    verifyNoInteractions(orchestrator.service, orchestrator.recorder);
  }

  @Test
  void reviewRecordsUnexpectedFailuresButNotRejectedDecisions() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = 1L;
    var failure = new IllegalStateException("failure");
    when(orchestrator.service.review(any(), anyLong(), any(), any(), any())).thenAnswer(call -> {
      ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
      throw failure;
    });
    assertSame(failure, assertThrows(IllegalStateException.class,
        () -> orchestrator.review(id, 4, WorkflowExecution.Decision.RESUME, "reason")));
    verify(orchestrator.recorder).record(id, 7, 4, "issuer", "subject", failure);
    reset(orchestrator.recorder);
    doThrow(new JobWorkflowAnswerOrchestrator.Rejected("closed"))
        .when(orchestrator.service).review(any(), anyLong(), any(), any(), any());
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.review(id, 4, WorkflowExecution.Decision.RESUME, "reason"));
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void reviewWithFinalsRecordsUnexpectedFailures() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = 1L;
    var failure = new IllegalStateException("failure with finals");
    when(orchestrator.service.review(any(), anyLong(), any(), any(), any(), any())).thenAnswer(call -> {
      ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
      throw failure;
    });
    assertSame(failure, assertThrows(IllegalStateException.class,
        () -> orchestrator.review(id, 4, WorkflowExecution.Decision.RESUME, "reason", List.of(UUID.randomUUID()))));
    verify(orchestrator.recorder).record(id, 7, 4, "issuer", "subject", failure);
  }

  @Test
  void commandRecordsOnlyAuthorizedUnexpectedFailures() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = 1L;
    var cursor = new WorkflowCursor("section", "rule");
    var failure = new IllegalStateException("failure");
    when(orchestrator.service.command(any(), anyLong(), any(), any(), any())).thenAnswer(call -> {
      ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
      throw failure;
    });
    assertSame(failure, assertThrows(IllegalStateException.class,
        () -> orchestrator.command(id, 4, cursor, WorkflowExecution.Command.TECH_REVIEW)));
    verify(orchestrator.recorder).record(id, 7, 4, "issuer", "subject", failure);
  }

  @Test
  void terminateRecordsAuthorizedUnexpectedFailures() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = 1L;
    var cursor = new WorkflowCursor("section", "rule");
    var failure = new IllegalStateException("terminate failure");
    when(orchestrator.service.terminate(any(), anyLong(), any(), any(), any())).thenAnswer(call -> {
      JobWorkflowAnswerOrchestrator.Attempt attempt = call.getArgument(4);
      if (attempt != null) attempt.authorized(7, "issuer", "subject");
      throw failure;
    });
    assertSame(failure, assertThrows(IllegalStateException.class,
        () -> orchestrator.terminate(id, 4, cursor, "termination reason")));
    verify(orchestrator.recorder).record(id, 7, 4, "issuer", "subject", failure);

    reset(orchestrator.service, orchestrator.recorder);
    doThrow(new JobWorkflowAnswerOrchestrator.Rejected("cannot terminate"))
        .when(orchestrator.service).terminate(any(), anyLong(), any(), any(), any());
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> orchestrator.terminate(id, 4, cursor, "termination reason"));
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void repairDecisionRecordsAuthorizedUnexpectedFailures() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = 1L;
    var failure = new IllegalStateException("repair failure");
    when(orchestrator.service.repairDecision(any(), anyLong(), any(), any(), any(), any())).thenAnswer(call -> {
      JobWorkflowAnswerOrchestrator.Attempt attempt = call.getArgument(4);
      if (attempt != null) attempt.authorized(7, "issuer", "subject");
      throw failure;
    });
    assertSame(failure, assertThrows(IllegalStateException.class,
        () -> orchestrator.repairDecision(id, 4, WorkflowExecution.RepairDecision.REPAIR_DONE, "fixed", List.of())));
    verify(orchestrator.recorder).record(id, 7, 4, "issuer", "subject", failure);

    reset(orchestrator.service, orchestrator.recorder);
    doThrow(new ForbiddenException("denied"))
        .when(orchestrator.service).repairDecision(any(), anyLong(), any(), any(), any(), any());
    assertThrows(ForbiddenException.class,
        () -> orchestrator.repairDecision(id, 4, WorkflowExecution.RepairDecision.REPAIR_DONE, "fixed", List.of()));
    verifyNoInteractions(orchestrator.recorder);
  }

  @Test
  void answerWithEvidenceRecordsAuthorizedUnexpectedFailures() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = 1L;
    var cursor = new WorkflowCursor("section", "rule");
    var failure = new IllegalStateException("evidence answer failure");
    when(orchestrator.service.answer(any(), anyLong(), any(), any(), any(), any(), any())).thenAnswer(call -> {
      ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
      throw failure;
    });
    assertSame(failure, assertThrows(IllegalStateException.class,
        () -> orchestrator.answer(id, 4, cursor, WorkflowOutcome.Answer.PASS, List.of(UUID.randomUUID()), List.of())));
    verify(recorder(orchestrator)).record(id, 7, 4, "issuer", "subject", failure);
  }

  private static JobWorkflowFailureRecorder recorder(JobWorkflowAnswerOrchestrator orchestrator) {
    return orchestrator.recorder;
  }
}