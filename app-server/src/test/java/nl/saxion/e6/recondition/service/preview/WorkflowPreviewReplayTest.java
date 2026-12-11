package nl.saxion.e6.recondition.service.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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

  private WorkflowSnapshot snapshot(boolean scrap, boolean finalPhotoRequired, boolean defectPhotoRequired) {
    var rules = List.of(
        new WorkflowSnapshot.Rule("first", RuleType.INSPECTION_POINT, "First", "", BigDecimal.ONE, null, null, defectPhotoRequired),
        new WorkflowSnapshot.Rule("second", RuleType.INSPECTION_POINT, "Second", "", BigDecimal.ONE, null, null, false));
    var section = new WorkflowSnapshot.Section("section", "section", "Section", WorkflowPhaseType.INSPECTION,
        rules, BigDecimal.valueOf(3), BigDecimal.valueOf(7), scrap);
    return new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1,
        nl.saxion.e6.recondition.domain.ConfigVersionStateType.PUBLISHED,
        new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", nl.saxion.e6.recondition.domain.ConfigSetScopeType.ORGANIZATION))),
        List.of(section), java.util.Map.of(), false, finalPhotoRequired);
  }

  private WorkflowSnapshot snapshot(boolean scrap) {
    return snapshot(scrap, false, false);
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
  void repairLifecycleSimulation() {
    var help = new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.TECH_REVIEW);
    var toRepair = new WorkflowPreviewReplay.Review(FIRST, WorkflowExecution.Decision.REPAIR, "Send to repair bench");
    var inRepairResult = run(true, help, toRepair);
    assertEquals(WorkflowExecution.Status.IN_REPAIR, inRepairResult.status());
    assertEquals(FIRST, inRepairResult.cursor());

    var holdResult = run(true, help, toRepair,
        new WorkflowPreviewReplay.Repair(FIRST, WorkflowExecution.RepairDecision.HOLD, "Parts on backorder"));
    assertEquals(WorkflowExecution.Status.ON_HOLD, holdResult.status());

    var scrapResult = run(true, help, toRepair,
        new WorkflowPreviewReplay.Repair(FIRST, WorkflowExecution.RepairDecision.SCRAP_DEVICE, "Beyond economic repair"));
    assertEquals(WorkflowExecution.Status.SCRAPPED, scrapResult.status());

    var repairedResult = run(true, help, toRepair,
        new WorkflowPreviewReplay.Repair(FIRST, WorkflowExecution.RepairDecision.REPAIR_DONE, "Replaced blown capacitor"));
    assertEquals(WorkflowExecution.Status.REPAIRED, repairedResult.status());
    assertEquals(FIRST, repairedResult.cursor());

    var resumedResult = run(true, help, toRepair,
        new WorkflowPreviewReplay.Repair(FIRST, WorkflowExecution.RepairDecision.REPAIR_DONE, "Replaced blown capacitor"),
        new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.RESUME));
    assertEquals(WorkflowExecution.Status.IN_PROGRESS, resumedResult.status());
    assertEquals(FIRST, resumedResult.cursor());
    assertEquals(List.of(), resumedResult.outcomes().get(0));
  }

  @Test
  void evidenceSimulationWithFinalAndDefectRequirements() {
    var snapFinal = snapshot(true, true, false);
    var historyPending = new WorkflowPreviewReplay.History(WorkflowPreviewReplay.EvidenceEligibility.REQUIRED, List.of(
        answer(FIRST, WorkflowExecution.Outcome.PASS),
        answer(SECOND, WorkflowExecution.Outcome.PASS)));
    var pendingResult = replay.replay(snapFinal, historyPending);
    assertEquals(WorkflowExecution.Status.PENDING_EVIDENCE, pendingResult.status());
    assertEquals(WorkflowExecution.Status.COMPLETED, pendingResult.intendedDisposition());

    var historyResolved = new WorkflowPreviewReplay.History(WorkflowPreviewReplay.EvidenceEligibility.REQUIRED, List.of(
        answer(FIRST, WorkflowExecution.Outcome.PASS),
        answer(SECOND, WorkflowExecution.Outcome.PASS),
        new WorkflowPreviewReplay.ResolveEvidence(SECOND, false)));
    var completedResult = replay.replay(snapFinal, historyResolved);
    assertEquals(WorkflowExecution.Status.COMPLETED, completedResult.status());
    assertNull(completedResult.intendedDisposition());

    var snapDefect = snapshot(true, false, true);
    var defectPending = replay.replay(snapDefect, new WorkflowPreviewReplay.History(
        WorkflowPreviewReplay.EvidenceEligibility.REQUIRED, List.of(
        answer(FIRST, WorkflowExecution.Outcome.FAIL),
        answer(SECOND, WorkflowExecution.Outcome.FAIL))));
    assertEquals(WorkflowExecution.Status.PENDING_EVIDENCE, defectPending.status());
    assertEquals(WorkflowExecution.Status.SCRAPPED, defectPending.intendedDisposition());

    var defectResolved = replay.replay(snapDefect, new WorkflowPreviewReplay.History(
        WorkflowPreviewReplay.EvidenceEligibility.REQUIRED, List.of(
        answer(FIRST, WorkflowExecution.Outcome.FAIL),
        answer(SECOND, WorkflowExecution.Outcome.FAIL),
        new WorkflowPreviewReplay.ResolveEvidence(SECOND, true))));
    assertEquals(WorkflowExecution.Status.SCRAPPED, defectResolved.status());
  }

  @Test
  void handlingInstructionsSurfaced() {
    var gate = new WorkflowSnapshot.Rule("gate", RuleType.SAFETY_GATE, "High Voltage Check", "", null,
        WorkflowSnapshot.HazardousAnswer.YES, WorkflowSnapshot.EscalationPriority.URGENT, false,
        true, "Discharge capacitors using grounding stick before touching chassis.");
    var section = new WorkflowSnapshot.Section("sec", "sec", "Safety", WorkflowPhaseType.SAFETY_CHECK,
        List.of(gate), null, null, false);
    var snap = new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1,
        nl.saxion.e6.recondition.domain.ConfigVersionStateType.PUBLISHED,
        new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", nl.saxion.e6.recondition.domain.ConfigSetScopeType.ORGANIZATION))),
        List.of(section), java.util.Map.of(), false, false);
    var gateCursor = new WorkflowCursor("sec", "gate");

    var initial = replay.replay(snap, new WorkflowPreviewReplay.History(WorkflowPreviewReplay.EvidenceEligibility.FREE, List.of()));
    assertEquals("Discharge capacitors using grounding stick before touching chassis.", initial.handlingInstructions());

    var failed = replay.replay(snap, new WorkflowPreviewReplay.History(WorkflowPreviewReplay.EvidenceEligibility.FREE, List.of(
        new WorkflowPreviewReplay.Answer(gateCursor, WorkflowExecution.Outcome.FAIL))));
    assertEquals(WorkflowExecution.Status.SCRAPPED, failed.status());
    assertEquals("Discharge capacitors using grounding stick before touching chassis.", failed.handlingInstructions());
  }

  @Test
  void rejectsInvalidLifecycleTransitions() {
    assertThrows(IllegalStateException.class, () -> run(true,
        new WorkflowPreviewReplay.Repair(FIRST, WorkflowExecution.RepairDecision.REPAIR_DONE, "test")));
    assertThrows(IllegalStateException.class, () -> run(true,
        new WorkflowPreviewReplay.ResolveEvidence(FIRST, false)));
    var help = new WorkflowPreviewReplay.Command(FIRST, WorkflowExecution.Command.TECH_REVIEW);
    assertThrows(IllegalArgumentException.class, () -> run(true, help,
        new WorkflowPreviewReplay.Review(FIRST, WorkflowExecution.Decision.REPAIR, "   ")));
  }
}
