package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.JobWorkflowEventDao;
import nl.saxion.e6.recondition.repository.JobWorkflowStateDao;
import org.junit.jupiter.api.Test;

class JobWorkflowPersistenceReplayTest {
  private static final WorkflowCursor ONE = new WorkflowCursor("safety", "one");
  private static final WorkflowCursor TWO = new WorkflowCursor("safety", "two");
  private static final WorkflowCursor THREE = new WorkflowCursor("safety", "three");
  private static final WorkflowInvalidation NONE = new WorkflowInvalidation(List.of());

  @Test
  void replaysRepairDecisionsAndEvidenceResolution() {
    var review = new JobWorkflowPersistence.Review(TWO, WorkflowExecution.Decision.REPAIR,
        WorkflowExecution.Priority.NORMAL, "issuer", "subject", "repair");
    var prefix = List.of(event(1, "START", List.of(), NONE, null, null), answer(2, ONE),
        event(3, "TECH_REVIEW", List.of(), NONE, null, TWO), event(4, "REVIEW", List.of(), NONE, review, null));
    for (var decision : WorkflowExecution.RepairDecision.values()) {
      boolean pending = decision == WorkflowExecution.RepairDecision.SCRAP_DEVICE;
      var invalidation = decision == WorkflowExecution.RepairDecision.COMPLETE ? new WorkflowInvalidation(List.of(ONE)) : NONE;
      var repair = new JobWorkflowPersistence.RepairDecision(TWO, decision, "issuer", "subject", "reason");
      var history = new ArrayList<>(prefix);
      history.add(new JobWorkflowPersistence.Event(5, "REPAIR_DECISION", List.of(), invalidation, null, null,
          pending, null, null, repair));
      var lifecycle = decision == WorkflowExecution.RepairDecision.COMPLETE ? WorkflowLifecycle.REPAIRED
          : pending ? WorkflowLifecycle.PENDING_EVIDENCE : WorkflowLifecycle.ON_HOLD;
      var cursor = decision == WorkflowExecution.RepairDecision.COMPLETE ? ONE : TWO;
      var state = new JobWorkflowPersistence.State("snapshot", lifecycle, cursor, 5);
      assertEquals(lifecycle.name(), JobWorkflowPersistence.replay(adapter(), history, state).status().name());
      if (pending) {
        history.add(new JobWorkflowPersistence.Event(6, "EVIDENCE_RESOLVED", List.of(), NONE, null, TWO, false, "SCRAPPED"));
        assertEquals(WorkflowExecution.Status.SCRAPPED, JobWorkflowPersistence.replay(adapter(), history,
            new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.SCRAPPED, TWO, 6)).status());
      }
    }
    var corrupt = new ArrayList<>(prefix);
    corrupt.add(new JobWorkflowPersistence.Event(5, "REPAIR_DECISION", List.of(), NONE, null, null, false, null, null,
        new JobWorkflowPersistence.RepairDecision(TWO, WorkflowExecution.RepairDecision.COMPLETE, "issuer", "subject", "reason")));
    assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter(), corrupt,
        new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.REPAIRED, ONE, 5)));
  }

  @Test
  void replaysTerminationAndRejectsInvalidHistory() {
    var termination = new JobWorkflowPersistence.Termination(ONE, "issuer", "subject", "reason");
    var terminated = new JobWorkflowPersistence.Event(2, "TERMINATE", List.of(), NONE, null, null,
        false, null, termination);
    var state = new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.TERMINATED, ONE, 2);
    var start = event(1, "START", List.of(), NONE, null, null);
    assertEquals(WorkflowExecution.Status.TERMINATED,
        JobWorkflowPersistence.replay(adapter(), List.of(start, terminated), state).status());
    var wrongCursor = new JobWorkflowPersistence.Event(2, "TERMINATE", List.of(), NONE, null, null,
        false, null, new JobWorkflowPersistence.Termination(TWO, "issuer", "subject", "reason"));
    assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter(), List.of(start, wrongCursor), state));
    var missingActor = new JobWorkflowPersistence.Event(2, "TERMINATE", List.of(), NONE, null, null,
        false, null, new JobWorkflowPersistence.Termination(ONE, "", "subject", "reason"));
    assertThrows(IllegalStateException.class, () -> JobWorkflowPersistence.replay(adapter(), List.of(start, missingActor), state));
  }

  @Test
  void writesTerminationThroughRevisionBoundary() throws Exception {
    var writer = new JobWorkflowPersistence();
    var revisions = mock(JobRevisionBoundary.class);
    var states = mock(JobWorkflowStateDao.class);
    var events = mock(JobWorkflowEventDao.class);
    var job = mock(Job.class);
    var id = UUID.randomUUID();
    var snapshot = new ObjectMapper().writeValueAsString(new WorkflowSnapshot(3,
        List.of(source()), List.of(), java.util.Map.of(), false, false));
    inject(writer, "revisions", revisions);
    inject(writer, "states", states);
    inject(writer, "events", events);
    when(revisions.lock(id, 1)).thenReturn(Optional.of(job));
    when(job.getVersion()).thenReturn(5L);
    var termination = new JobWorkflowPersistence.Termination(ONE, "issuer", "subject", "reason");
    assertEquals(5, writer.writeTermination(id, 1, 4, snapshot, WorkflowLifecycle.TERMINATED, ONE, termination));
    verify(revisions).requireRevision(job, 4);
    verify(events).appendTermination(id, "safety", "one", "issuer", "subject", "reason");
    verify(states).upsert(id, snapshot, WorkflowLifecycle.TERMINATED, ONE);
    verify(job).markWorkflowWrite();
    verify(states).flush();
    assertThrows(IllegalArgumentException.class, () -> writer.writeTermination(id, 1, 4, snapshot,
        WorkflowLifecycle.TERMINATED, TWO, termination));
    assertThrows(IllegalArgumentException.class, () -> writer.writeTermination(id, 1, 4, snapshot,
        WorkflowLifecycle.TERMINATED, ONE, new JobWorkflowPersistence.Termination(ONE, "issuer", "subject", " ")));
    assertThrows(IllegalArgumentException.class, () -> writer.write(id, 1, 4, snapshot,
        WorkflowLifecycle.TERMINATED, ONE, "TERMINATE", List.of(), NONE));
  }

  @Test
  void replaysPendingDispositionAndResolution() {
    var pending = new JobWorkflowPersistence.Event(4, "ANSWER",
        List.of(new WorkflowOutcome(THREE, WorkflowOutcome.Answer.PASS)), NONE, null, null, true, null);
    var history = new ArrayList<>(List.of(event(1, "START", List.of(), NONE, null, null), answer(2, ONE),
        answer(3, TWO), pending));
    var state = new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.PENDING_EVIDENCE, THREE, 4);
    assertEquals(WorkflowExecution.Status.PENDING_EVIDENCE, JobWorkflowPersistence.replay(adapter(), history, state).status());
    history.add(event(5, "EVIDENCE_PROGRESS", List.of(), NONE, null, null));
    assertEquals(WorkflowExecution.Status.PENDING_EVIDENCE, JobWorkflowPersistence.replay(adapter(), history, state).status());
    history.add(new JobWorkflowPersistence.Event(6, "EVIDENCE_RESOLVED", List.of(), NONE, null, THREE, false, "COMPLETED"));
    var completed = new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.COMPLETED, THREE, 6);
    assertEquals(WorkflowExecution.Status.COMPLETED, JobWorkflowPersistence.replay(adapter(), history, completed).status());
    history.add(new JobWorkflowPersistence.Event(7, "EVIDENCE_RESOLVED", List.of(), NONE, null, THREE, false, "COMPLETED"));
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
    return new WorkflowRehydration(new WorkflowSnapshot(3, List.of(source()),
        List.of(section), java.util.Map.of(), false, false));
  }

  private static WorkflowSnapshot.SourceConfiguration source() {
    return new WorkflowSnapshot.SourceConfiguration(1L, 1, nl.saxion.e6.recondition.domain.ConfigVersionStateType.PUBLISHED,
        new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", nl.saxion.e6.recondition.domain.ConfigSetScopeType.ORGANIZATION));
  }

  private static WorkflowSnapshot.Rule rule(String id) {
    return new WorkflowSnapshot.Rule(id, RuleType.INSPECTION_POINT, id, null, BigDecimal.ZERO, null, null);
  }

  @Test
  void resolvesOnlyTheReplayedIntendedDisposition() throws Exception {
    var writer = spy(new JobWorkflowPersistence());
    var revisions = mock(JobRevisionBoundary.class);
    var states = mock(JobWorkflowStateDao.class);
    var events = mock(JobWorkflowEventDao.class);
    var job = mock(Job.class);
    var id = UUID.randomUUID();
    var section = new WorkflowSnapshot.Section("safety", "safety", "Safety", WorkflowPhaseType.SAFETY_CHECK,
        List.of(rule("one"), rule("two"), rule("three")), null, null, true);
    var snapshot = new ObjectMapper().writeValueAsString(new WorkflowSnapshot(3,
        List.of(source()), List.of(section), java.util.Map.of(), false, false));
    var state = new JobWorkflowPersistence.State(snapshot, WorkflowLifecycle.PENDING_EVIDENCE, THREE, 4);
    var history = List.of(event(1, "START", List.of(), NONE, null, null), answer(2, ONE), answer(3, TWO),
        new JobWorkflowPersistence.Event(4, "ANSWER", List.of(new WorkflowOutcome(THREE, WorkflowOutcome.Answer.PASS)),
            NONE, null, null, true, null));
    inject(writer, "revisions", revisions);
    inject(writer, "states", states);
    inject(writer, "events", events);
    when(revisions.lock(id, 1)).thenReturn(Optional.of(job));
    doReturn(Optional.of(state)).when(writer).readState(id, 1);
    doReturn(history).when(writer).readEvents(id, 1);
    when(events.appendResolution(id, "safety", "three", "COMPLETED")).thenReturn(5L);

    assertThrows(IllegalStateException.class, () -> writer.resolveEvidence(id, 1, 4, state, "SCRAPPED"));
    verify(events, never()).appendResolution(any(), any(), any(), any());
    assertEquals(5, writer.resolveEvidence(id, 1, 4, state, "COMPLETED"));
    verify(revisions, times(2)).requireRevision(job, 4);
    verify(states).upsert(id, snapshot, WorkflowLifecycle.COMPLETED, THREE);
    verify(job).markWorkflowWrite();
    verify(states).flush();
  }

  @Test
  void recordsProgressWithoutChangingStateAndRejectsClosedJobs() throws Exception {
    var writer = spy(new JobWorkflowPersistence());
    var revisions = mock(JobRevisionBoundary.class);
    var states = mock(JobWorkflowStateDao.class);
    var events = mock(JobWorkflowEventDao.class);
    var job = mock(Job.class);
    var id = UUID.randomUUID();
    inject(writer, "revisions", revisions);
    inject(writer, "states", states);
    inject(writer, "events", events);
    when(revisions.lock(id, 1)).thenReturn(Optional.of(job));
    doReturn(Optional.of(new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.PENDING_EVIDENCE, THREE, 4)))
        .when(writer).readState(id, 1);
    when(events.append(id, "EVIDENCE_PROGRESS")).thenReturn(5L);
    assertEquals(5, writer.recordEvidenceProgress(id, 1, 4));
    verify(revisions).requireRevision(job, 4);
    verify(job).markWorkflowWrite();
    verify(states).flush();
    verify(states, never()).upsert(any(), any(), any(), any());
    doReturn(Optional.of(new JobWorkflowPersistence.State("snapshot", WorkflowLifecycle.COMPLETED, THREE, 5)))
        .when(writer).readState(id, 1);
    assertThrows(IllegalStateException.class, () -> writer.recordEvidenceProgress(id, 1, 5));
    verify(events, times(1)).append(id, "EVIDENCE_PROGRESS");
  }

  private static void inject(Object target, String name, Object value) throws Exception {
    var field = JobWorkflowPersistence.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}
