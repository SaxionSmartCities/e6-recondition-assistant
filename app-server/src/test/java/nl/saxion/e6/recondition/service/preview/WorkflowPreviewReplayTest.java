package nl.saxion.e6.recondition.service.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import org.junit.jupiter.api.Test;

class WorkflowPreviewReplayTest {
  private static final WorkflowCursor FIRST = new WorkflowCursor("section", "first");
  private static final WorkflowCursor SECOND = new WorkflowCursor("section", "second");
  private final WorkflowPreviewReplay replay = new WorkflowPreviewReplay();

  private WorkflowSnapshot snapshot(boolean scrap) {
    var rules = List.of(
        new WorkflowSnapshot.Rule("first", RuleType.INSPECTION_POINT, "First", "", BigDecimal.ONE, null, null),
        new WorkflowSnapshot.Rule("second", RuleType.INSPECTION_POINT, "Second", "", BigDecimal.ONE, null, null));
    var section = new WorkflowSnapshot.Section("section", "section", "Section", WorkflowPhaseType.INSPECTION,
        rules, BigDecimal.valueOf(3), BigDecimal.valueOf(7), scrap);
    return new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1,
        nl.saxion.e6.recondition.domain.ConfigVersionStateType.PUBLISHED,
        new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", nl.saxion.e6.recondition.domain.ConfigSetScopeType.ORGANIZATION))), List.of(section), java.util.Map.of(), false, false);
  }

  private WorkflowPreviewReplay.Result run(boolean scrap, WorkflowPreviewReplay.Event... events) {
    return replay.replay(snapshot(scrap), new WorkflowPreviewReplay.History(
        WorkflowPreviewReplay.EvidenceEligibility.FREE, List.of(events)));
  }

  private WorkflowPreviewReplay.Answer answer(WorkflowCursor cursor, WorkflowExecution.Outcome outcome) {
    return new WorkflowPreviewReplay.Answer(cursor, outcome);
  }

  @Test
  void progressesAndCompletesWithScore() {
    var first = answer(FIRST, WorkflowExecution.Outcome.PASS);
    assertEquals(SECOND, run(true, first).cursor());
    var result = run(true, first, answer(SECOND, WorkflowExecution.Outcome.PASS));
    assertEquals(WorkflowExecution.Status.COMPLETED, result.status());
    assertEquals(new WorkflowExecution.Score(BigDecimal.valueOf(20), BigDecimal.valueOf(2)), result.scores().get(0));
  }

  @Test
  void commandsReplayAndInvalidateOutcomes() {
    var result = run(true, answer(FIRST, WorkflowExecution.Outcome.PASS),
        new WorkflowPreviewReplay.Command(SECOND, WorkflowExecution.Command.GO_BACK),
        new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.HOLD),
        new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.RESUME));
    assertEquals(FIRST, result.cursor());
    assertEquals(List.of(), result.outcomes().get(0));
    assertEquals(WorkflowExecution.Status.IN_PROGRESS, result.status());
  }

  @Test
  void escalationReviewAndScrap() {
    var help = new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.TECH_REVIEW);
    assertEquals(WorkflowExecution.Priority.NORMAL, run(true, help).priority());
    assertEquals(WorkflowExecution.Status.SCRAPPED, run(true, help,
        new WorkflowPreviewReplay.Review(FIRST, WorkflowExecution.Decision.SCRAP_DEVICE, "reviewed")).status());
    assertEquals(WorkflowExecution.Status.SCRAPPED, run(true,
        answer(FIRST, WorkflowExecution.Outcome.FAIL), answer(SECOND, WorkflowExecution.Outcome.FAIL)).status());
    assertEquals(WorkflowExecution.Status.ESCALATED, run(false,
        answer(FIRST, WorkflowExecution.Outcome.FAIL), answer(SECOND, WorkflowExecution.Outcome.FAIL)).status());
  }

  @Test
  void rejectsStaleInvalidAndOversizedHistory() {
    assertThrows(IllegalArgumentException.class, () -> run(true, answer(SECOND, WorkflowExecution.Outcome.PASS)));
    assertThrows(IllegalStateException.class, () -> run(true,
        new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.RESUME)));
    assertThrows(IllegalArgumentException.class, () -> new WorkflowPreviewReplay.History(
        WorkflowPreviewReplay.EvidenceEligibility.FREE,
        Collections.nCopies(WorkflowPreviewReplay.MAX_EVENTS + 1, answer(FIRST, WorkflowExecution.Outcome.PASS))));
  }

  @Test
  void rejectsEvidenceAndUnsupportedLifecycle() {
    for (var eligibility : List.of(WorkflowPreviewReplay.EvidenceEligibility.REQUIRED,
        WorkflowPreviewReplay.EvidenceEligibility.UNKNOWN)) {
      assertThrows(IllegalArgumentException.class, () -> replay.replay(snapshot(true),
          new WorkflowPreviewReplay.History(eligibility, List.of())));
    }
    assertThrows(IllegalArgumentException.class, () -> run(true, new WorkflowPreviewReplay.Evidence(FIRST)));
    assertThrows(IllegalArgumentException.class, () -> run(true, new WorkflowPreviewReplay.Lifecycle(FIRST, "repair")));
    assertThrows(IllegalArgumentException.class, () -> run(true,
        new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.TECH_REVIEW),
        new WorkflowPreviewReplay.Review(FIRST, WorkflowExecution.Decision.REPAIR, "repair")));
  }
}