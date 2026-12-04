package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.OptimisticLockException;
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
    var id = UUID.randomUUID();
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(null, 1, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, -1, cursor, WorkflowOutcome.Answer.PASS));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, 1, null, WorkflowOutcome.Answer.PASS));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> orchestrator.answer(id, 1, cursor, null));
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
    var id = UUID.randomUUID();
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
    var id = UUID.randomUUID();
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
    when(service.answer(any(), anyLong(), any(), any(), any())).thenAnswer(call -> {
      ((JobWorkflowAnswerOrchestrator.Attempt) call.getArgument(4)).authorized(7, "issuer", "subject");
      throw new OptimisticLockException("stale");
    });
    assertThrows(OptimisticLockException.class, () -> orchestrator.answer(UUID.randomUUID(), 1,
        new WorkflowCursor("section", "rule"), WorkflowOutcome.Answer.PASS));
    verifyNoInteractions(recorder);
  }

  @Test
  void malformedReviewIsRejectedBeforeServiceOrFailureRecording() {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = UUID.randomUUID();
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
    verifyNoInteractions(orchestrator.service, orchestrator.recorder);
  }

  @Test
  void reviewRecordsUnexpectedFailuresButNotRejectedDecisions() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = UUID.randomUUID();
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
  void commandRecordsOnlyAuthorizedUnexpectedFailures() throws Exception {
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = mock(JobWorkflowApplicationService.class);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var id = UUID.randomUUID();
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
}