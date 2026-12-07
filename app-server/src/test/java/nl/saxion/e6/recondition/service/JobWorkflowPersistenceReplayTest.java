package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import org.junit.jupiter.api.Test;

class JobWorkflowPersistenceReplayTest {
  private static final WorkflowCursor ONE = new WorkflowCursor("safety", "one");
  private static final WorkflowCursor TWO = new WorkflowCursor("safety", "two");
  private static final WorkflowCursor THREE = new WorkflowCursor("safety", "three");
  private static final WorkflowInvalidation NONE = new WorkflowInvalidation(List.of());

  @Test
  void replaysPendingDispositionAndResolution() {
    var pending = new JobWorkflowPersistence.Event(4, "ANSWER",
        List.of(new WorkflowOutcome(THREE, WorkflowOutcome.Answer.PASS)), NONE, null, null, true, null);
    var history = new ArrayList<>(List.of(event(1, "START", List.of(), NONE, null, null), answer(2, ONE),
        answer(3, TWO), pending));
    var state = new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.PENDING_EVIDENCE, THREE, 4);
    assertEquals(WorkflowExecution.Status.PENDING_EVIDENCE, JobWorkflowPersistence.replay(adapter(), history, state).status());
    history.add(new JobWorkflowPersistence.Event(5, "EVIDENCE_RESOLVED", List.of(), NONE, null, THREE, false, "COMPLETED"));
    var completed = new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.COMPLETED, THREE, 5);
    assertEquals(WorkflowExecution.Status.COMPLETED, JobWorkflowPersistence.replay(adapter(), history, completed).status());
    history.add(new JobWorkflowPersistence.Event(6, "EVIDENCE_RESOLVED", List.of(), NONE, null, THREE, false, "COMPLETED"));
    assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter(), history, completed));
  }

  @Test
  void replaysGoBackAndRejectsCorruptInvalidation() {
    var history = List.of(event(1, "START", List.of(), NONE, null, null), answer(2, ONE),
        answer(3, TWO), event(4, "GO_BACK", List.of(), new WorkflowInvalidation(List.of(TWO)), null, THREE));
    var state = new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.IN_PROGRESS, TWO, 4);
    var result = JobWorkflowPersistence.replay(adapter(), history, state);
    assertEquals(new WorkflowExecution.Cursor(0, 1), result.cursor());
    assertEquals(List.of(WorkflowExecution.Outcome.PASS), result.outcomes().getFirst());
    var corrupt = new ArrayList<>(history);
    corrupt.set(3, event(4, "GO_BACK", List.of(), NONE, null, THREE));
    assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter(), corrupt, state));
  }

  @Test
  void replaysEventTimeCursorsAndRejectsIncorrectInvalidations() {
    var adapter = adapter();
    for (String assistance : List.of("HELP", "TECH_REVIEW")) {
      var priority = assistance.equals("HELP") ? WorkflowExecution.Priority.URGENT : WorkflowExecution.Priority.NORMAL;
      var review = new JobWorkflowPersistence.Review(TWO, WorkflowExecution.Decision.RESUME, priority,
          "issuer", "subject", "reason");
      var history = List.of(
          event(1, "START", List.of(), NONE, null, null),
          answer(2, ONE),
          event(3, assistance, List.of(), NONE, null, TWO),
          event(4, "REVIEW", List.of(), NONE, review, null),
          event(5, "RESUME", List.of(), new WorkflowInvalidation(List.of(ONE)), null, TWO),
          answer(6, ONE),
          answer(7, TWO));
      var state = new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.IN_PROGRESS, THREE, 7);

      var result = JobWorkflowPersistence.replay(adapter, history, state);
      assertEquals(new WorkflowExecution.Cursor(0, 2), result.cursor());
      assertEquals(WorkflowExecution.Status.IN_PROGRESS, result.status());
      assertEquals(List.of(WorkflowExecution.Outcome.PASS, WorkflowExecution.Outcome.PASS), result.outcomes().getFirst());

      var wrongCursor = new ArrayList<>(history);
      wrongCursor.set(2, event(3, assistance, List.of(), NONE, null, THREE));
      assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter, wrongCursor, state));
      var wrongResumeCursor = new ArrayList<>(history);
      wrongResumeCursor.set(4, event(5, "RESUME", List.of(), new WorkflowInvalidation(List.of(ONE)), null, THREE));
      assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter, wrongResumeCursor, state));
      for (var invalidation : List.of(NONE, new WorkflowInvalidation(List.of(ONE, TWO)))) {
        var wrongInvalidation = new ArrayList<>(history);
        wrongInvalidation.set(4, event(5, "RESUME", List.of(), invalidation, null, TWO));
        assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter, wrongInvalidation, state));
      }
      var wrongReview = new ArrayList<>(history);
      wrongReview.set(3, event(4, "REVIEW", List.of(), new WorkflowInvalidation(List.of(ONE)), review, null));
      assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter, wrongReview, state));
    }
  }

  private static JobWorkflowPersistence.Event answer(long id, WorkflowCursor cursor) {
    return event(id, "ANSWER", List.of(new WorkflowOutcome(cursor, WorkflowOutcome.Answer.PASS)), NONE, null, null);
  }

  private static JobWorkflowPersistence.Event event(long id, String type, List<WorkflowOutcome> outcomes,
      WorkflowInvalidation invalidation, JobWorkflowPersistence.Review review, WorkflowCursor cursor) {
    return new JobWorkflowPersistence.Event(id, type, outcomes, invalidation, review, cursor);
  }

  private static WorkflowRehydration adapter() {
    var rules = List.of(rule("one"), rule("two"), rule("three"));
    var section = new WorkflowSnapshot.Section("safety", "safety", "Safety", WorkflowPhaseType.SAFETY_CHECK,
        rules, null, null, true);
    return new WorkflowRehydration(new WorkflowSnapshot(1, new WorkflowSnapshot.Source("v", "{}"), null,
        List.of(section)));
  }

  private static WorkflowSnapshot.Rule rule(String id) {
    return new WorkflowSnapshot.Rule(id, RuleType.INSPECTION_POINT, id, null, BigDecimal.ZERO, null, null);
  }
}
