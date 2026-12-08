package nl.saxion.e6.recondition.domain.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Cursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Outcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Priority;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Rule;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.RuleType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Score;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Section;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.State;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Status;
import org.junit.jupiter.api.Test;

class WorkflowExecutionTest {
    @Test
    void safetyGateFailureWithScrapOnFailureDirectlyScrapsOrRequiresEvidence() {
        Rule gate = new Rule(RuleType.SAFETY_GATE, null, Priority.URGENT, true, "Wear insulated gloves");
        Section safety = new Section(List.of(gate), null, null, false, WorkflowPhaseType.SAFETY_CHECK);
        State start = WorkflowExecution.start(List.of(safety));

        State scrapped = WorkflowExecution.answer(start, start.cursor(), Outcome.FAIL, false);
        assertEquals(Status.SCRAPPED, scrapped.status());
        assertNull(scrapped.intendedDisposition());

        State pending = WorkflowExecution.answer(start, start.cursor(), Outcome.FAIL, true);
        assertEquals(Status.PENDING_EVIDENCE, pending.status());
        assertEquals(Status.SCRAPPED, pending.intendedDisposition());
    }

    @Test
    void safetyGateFailureWithoutScrapOnFailureEscalates() {
        Rule gate = new Rule(RuleType.SAFETY_GATE, null, Priority.URGENT, false, "Do not touch exposed wires");
        Section safety = new Section(List.of(gate), null, null, false, WorkflowPhaseType.SAFETY_CHECK);
        State start = WorkflowExecution.start(List.of(safety));

        State escalated = WorkflowExecution.answer(start, start.cursor(), Outcome.FAIL, false);
        assertEquals(Status.ESCALATED, escalated.status());
        assertEquals(Priority.URGENT, escalated.priority());
    }

    @Test
    void terminatesRepairedJobAtResetCursorAndRejectsFurtherWork() {
        Section empty = section(List.of(), null, null, false);
        Section scored = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", false);
        State progress = answer(WorkflowExecution.start(List.of(empty, scored, scored)), Outcome.PASS);
        State escalated = answer(progress, Outcome.FAIL);
        State repair = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.REPAIR, "repair");
        State repaired = WorkflowExecution.repairDecision(repair, repair.cursor(),
                WorkflowExecution.RepairDecision.REPAIR_DONE, "fixed", false);

        assertEquals(Status.REPAIRED, repaired.status());
        assertEquals(new Cursor(1, 0), repaired.cursor());
        assertThrows(IllegalStateException.class, () -> WorkflowExecution.terminate(repaired, repair.cursor(), "stop"));
        assertThrows(IllegalArgumentException.class, () -> WorkflowExecution.terminate(repaired, repaired.cursor(), " "));
        assertThrows(IllegalArgumentException.class, () -> WorkflowExecution.terminate(repaired, repaired.cursor(), null));
        State terminated = WorkflowExecution.terminate(repaired, repaired.cursor(), "stop");
        assertEquals(Status.TERMINATED, terminated.status());
        assertEquals(repaired.cursor(), terminated.cursor());
        assertEquals(repaired.outcomes(), terminated.outcomes());
        assertEquals(repaired.scores(), terminated.scores());
        assertNull(terminated.priority());
        assertNull(terminated.intendedDisposition());
        assertThrows(IllegalStateException.class, () -> answer(terminated, Outcome.PASS));
        assertThrows(IllegalStateException.class, () -> WorkflowExecution.command(terminated, terminated.cursor(),
                WorkflowExecution.Command.RESUME));
        assertThrows(IllegalStateException.class, () -> WorkflowExecution.terminate(terminated, terminated.cursor(), "again"));
    }

    @Test
    void repairCompletionResetsAllProgressAndResumesFromFirstExecutableRule() {
        Section empty = section(List.of(), null, null, false);
        Section scored = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", false);
        State progress = answer(WorkflowExecution.start(List.of(empty, scored, empty, scored)), Outcome.PASS);
        State escalated = answer(progress, Outcome.FAIL);
        State repair = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.REPAIR, "reason");
        State repaired = WorkflowExecution.repairDecision(repair, repair.cursor(),
                WorkflowExecution.RepairDecision.REPAIR_DONE, "fixed", false);
        assertEquals(Status.REPAIRED, repaired.status());
        assertEquals(new Cursor(1, 0), repaired.cursor());
        assertEquals(List.of(List.of(), List.of(), List.of(), List.of()), repaired.outcomes());
        assertEquals(java.util.Arrays.asList(null, null, null, null), repaired.scores());
        assertNotNull(repair.scores().get(1));
        assertNotNull(repair.scores().get(3));
        assertEquals(List.of(Outcome.FAIL), repair.outcomes().get(3));
        assertNull(repaired.priority());
        assertNull(repaired.intendedDisposition());
        assertThrows(IllegalStateException.class, () -> answer(repaired, Outcome.PASS));
        assertThrows(IllegalStateException.class, () -> WorkflowExecution.command(repaired, new Cursor(3, 0),
                WorkflowExecution.Command.RESUME));
        State resumed = WorkflowExecution.command(repaired, repaired.cursor(), WorkflowExecution.Command.RESUME);
        assertEquals(Status.IN_PROGRESS, resumed.status());
        assertEquals(Status.COMPLETED, answer(answer(resumed, Outcome.PASS), Outcome.PASS).status());
        assertEquals(Status.TERMINATED, WorkflowExecution.terminate(repaired, repaired.cursor(), "reason").status());
    }

    @Test
    void repairCancellationInvalidatesOnlyCurrentOutcomeAndScore() {
        Section scored = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", false);
        State progress = answer(WorkflowExecution.start(List.of(scored, scored)), Outcome.PASS);
        State escalated = answer(progress, Outcome.FAIL);
        State repair = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.REPAIR, "reason");
        State held = WorkflowExecution.repairDecision(repair, repair.cursor(),
                WorkflowExecution.RepairDecision.HOLD, "cancelled", false);
        assertEquals(Status.ON_HOLD, held.status());
        assertEquals(repair.cursor(), held.cursor());
        assertEquals(List.of(Outcome.PASS), held.outcomes().get(0));
        assertEquals(List.of(), held.outcomes().get(1));
        assertEquals(repair.scores().get(0), held.scores().get(0));
        assertNull(held.scores().get(1));
        State resumed = WorkflowExecution.command(held, held.cursor(), WorkflowExecution.Command.RESUME);
        assertEquals(Status.COMPLETED, answer(resumed, Outcome.PASS).status());
    }

    @Test
    void repairCancellationWithoutCurrentOutcomePreservesProgressUntilSafetyResume() {
        Section safety = new Section(List.of(rule(RuleType.INSPECTION_POINT, "1"),
                rule(RuleType.INSPECTION_POINT, "1")), d("0"), d("0"), false, WorkflowPhaseType.SAFETY_CHECK);
        State progress = answer(WorkflowExecution.start(List.of(safety)), Outcome.PASS);
        State escalated = WorkflowExecution.command(progress, progress.cursor(), WorkflowExecution.Command.TECH_REVIEW);
        State repair = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.REPAIR, "reason");
        State held = WorkflowExecution.repairDecision(repair, repair.cursor(),
                WorkflowExecution.RepairDecision.HOLD, "cancelled", false);
        assertEquals(progress.outcomes(), held.outcomes());
        assertEquals(progress.cursor(), held.cursor());
        State resumed = WorkflowExecution.command(held, held.cursor(), WorkflowExecution.Command.RESUME);
        assertEquals(new Cursor(0, 0), resumed.cursor());
        assertEquals(List.of(), resumed.outcomes().get(0));
    }

    @Test
    void repairScrapUsesEvidenceGateAndRejectsInvalidDecisions() {
        Section safety = section(List.of(rule(RuleType.SAFETY_GATE, "0")), null, null, false);
        State start = WorkflowExecution.start(List.of(safety));
        State escalated = answer(start, Outcome.FAIL);
        State repair = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.REPAIR, "reason");
        for (boolean outstanding : List.of(false, true)) {
            State result = WorkflowExecution.repairDecision(repair, repair.cursor(),
                    WorkflowExecution.RepairDecision.SCRAP_DEVICE, "unrepairable", outstanding);
            assertEquals(outstanding ? Status.PENDING_EVIDENCE : Status.SCRAPPED, result.status());
            assertEquals(outstanding ? Status.SCRAPPED : null, result.intendedDisposition());
            assertEquals(repair.outcomes(), result.outcomes());
            if (outstanding) {
                assertEquals(Status.SCRAPPED, WorkflowExecution.resolveEvidence(result, result.cursor(), Status.SCRAPPED).status());
            }
        }
        for (var decision : WorkflowExecution.RepairDecision.values()) {
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.repairDecision(start, start.cursor(), decision, "reason", false));
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.repairDecision(repair, new Cursor(1, 0), decision, "reason", false));
            assertThrows(IllegalArgumentException.class, () -> WorkflowExecution.repairDecision(repair, repair.cursor(), decision, " ", false));
            assertThrows(IllegalArgumentException.class, () -> WorkflowExecution.repairDecision(repair, repair.cursor(), decision, null, false));
        }
        assertThrows(NullPointerException.class, () -> WorkflowExecution.repairDecision(repair, repair.cursor(), null, "reason", false));
    }
    @Test
    void terminatesEveryAvailableOpenStateWithoutChangingProgress() {
        Section section = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", true);
        State start = WorkflowExecution.start(List.of(section));
        State escalated = WorkflowExecution.command(start, start.cursor(), WorkflowExecution.Command.TECH_REVIEW);
        State held = WorkflowExecution.command(start, start.cursor(), WorkflowExecution.Command.HOLD);
        State repair = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.REPAIR, "reason");
        State pendingComplete = WorkflowExecution.answer(start, start.cursor(), Outcome.PASS, true);
        State pendingScrap = WorkflowExecution.answer(start, start.cursor(), Outcome.FAIL, true);
        for (State open : List.of(start, escalated, held, repair, pendingComplete, pendingScrap)) {
            State terminated = WorkflowExecution.terminate(open, open.cursor(), "reason");
            assertEquals(Status.TERMINATED, terminated.status());
            assertEquals(open.cursor(), terminated.cursor());
            assertEquals(open.outcomes(), terminated.outcomes());
            assertEquals(open.scores(), terminated.scores());
            assertNull(terminated.priority());
            assertNull(terminated.intendedDisposition());
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.terminate(open, new Cursor(1, 0), "reason"));
            assertThrows(IllegalArgumentException.class, () -> WorkflowExecution.terminate(open, open.cursor(), "  "));
            assertThrows(IllegalArgumentException.class, () -> WorkflowExecution.terminate(open, open.cursor(), null));
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.terminate(terminated, terminated.cursor(), "reason"));
        }
        for (State closed : List.of(answer(start, Outcome.PASS), answer(start, Outcome.FAIL))) {
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.terminate(closed, closed.cursor(), "reason"));
        }
    }
    @Test
    void undoClosedDispositionAndResume() {
        Section first = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", true);
        Section second = section(List.of(rule(RuleType.INSPECTION_POINT, "1"),
                rule(RuleType.INSPECTION_POINT, "1")), "0", "0", true);
        State progress = answer(answer(WorkflowExecution.start(List.of(first, second)), Outcome.PASS), Outcome.PASS);
        for (Outcome last : Outcome.values()) {
            State closed = answer(progress, last);
            State held = WorkflowExecution.undo(closed, closed.cursor());
            assertEquals(Status.ON_HOLD, held.status());
            assertEquals(closed.cursor(), held.cursor());
            assertEquals(List.of(Outcome.PASS), held.outcomes().get(1));
            assertEquals(closed.scores().get(0), held.scores().get(0));
            assertNull(held.scores().get(1));
            assertNotNull(closed.scores().get(1));
            State resumed = WorkflowExecution.command(held, held.cursor(), WorkflowExecution.Command.RESUME);
            assertEquals(Status.COMPLETED, answer(resumed, Outcome.PASS).status());
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.undo(held, held.cursor()));
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.undo(closed, new Cursor(0, 0)));
        }
        State start = WorkflowExecution.start(List.of(first));
        State escalated = WorkflowExecution.command(start, start.cursor(), WorkflowExecution.Command.TECH_REVIEW);
        State scrapped = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.SCRAP_DEVICE, "reason");
        assertEquals(List.of(), WorkflowExecution.undo(scrapped, scrapped.cursor()).outcomes().get(0));
        State terminated = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.TERMINATE, "reason");
        State pending = WorkflowExecution.answer(start, start.cursor(), Outcome.PASS, true);
        for (State invalid : List.of(start, escalated, terminated, pending)) {
            assertThrows(IllegalStateException.class, () -> WorkflowExecution.undo(invalid, invalid.cursor()));
        }
    }
    @Test
    void reviewScrapWaitsForOutstandingEvidence() {
        Section section = section(List.of(rule(RuleType.SAFETY_GATE, "0")), null, null, false);
        State escalated = answer(WorkflowExecution.start(List.of(section)), Outcome.FAIL);
        State pending = WorkflowExecution.review(escalated, escalated.cursor(),
                WorkflowExecution.Decision.SCRAP_DEVICE, "reviewed", true);
        assertEquals(Status.PENDING_EVIDENCE, pending.status());
        assertEquals(Status.SCRAPPED, pending.intendedDisposition());
        assertEquals(escalated.cursor(), pending.cursor());
        assertNull(pending.priority());
        State scrapped = WorkflowExecution.review(escalated, escalated.cursor(),
                WorkflowExecution.Decision.SCRAP_DEVICE, "reviewed", false);
        assertEquals(Status.SCRAPPED, scrapped.status());
        assertNull(scrapped.intendedDisposition());
    }
    @Test
    void goBackSkipsEmptySectionsClearsScoresAndReanswersSafety() {
        var empty = section(List.of(), null, null, false);
        var scored = section(List.of(rule(RuleType.INSPECTION_POINT, "1"),
                rule(RuleType.APPROVED_ACTION, "1")), "0", "0", false);
        var safety = section(List.of(new Rule(RuleType.SAFETY_GATE, d("0"), Priority.URGENT),
                rule(RuleType.APPROVED_ACTION, "0")), null, null, false);
        var start = WorkflowExecution.start(List.of(empty, scored, empty, safety));
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(start, start.cursor(), WorkflowExecution.Command.GO_BACK));
        var progress = answer(answer(answer(start, Outcome.PASS), Outcome.PASS), Outcome.PASS);
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(progress, start.cursor(), WorkflowExecution.Command.GO_BACK));
        var back = WorkflowExecution.command(progress, progress.cursor(), WorkflowExecution.Command.GO_BACK);
        assertEquals(new Cursor(3, 0), back.cursor());
        assertEquals(List.of(), back.outcomes().get(3));
        assertNotNull(back.scores().get(1));
        var earlier = WorkflowExecution.command(back, back.cursor(), WorkflowExecution.Command.GO_BACK);
        assertEquals(new Cursor(1, 1), earlier.cursor());
        assertEquals(List.of(Outcome.PASS), earlier.outcomes().get(1));
        assertNull(earlier.scores().get(1));
        var first = WorkflowExecution.command(earlier, earlier.cursor(), WorkflowExecution.Command.GO_BACK);
        assertEquals(new Cursor(1, 0), first.cursor());
        assertEquals(List.of(), first.outcomes().get(1));
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(first, first.cursor(), WorkflowExecution.Command.GO_BACK));
        var recalculated = answer(answer(first, Outcome.FAIL), Outcome.PASS);
        assertEquals(new Score(d("10"), d("2")), recalculated.scores().get(1));
        var failedSafety = answer(recalculated, Outcome.FAIL);
        assertEquals(Status.ESCALATED, failedSafety.status());
        assertEquals(Priority.URGENT, failedSafety.priority());
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(failedSafety, failedSafety.cursor(), WorkflowExecution.Command.GO_BACK));
    }

    @Test
    void goBackAcrossSectionsRetainsEarlierScoresAndRecalculatesTarget() {
        var single = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", false);
        var pair = section(List.of(rule(RuleType.INSPECTION_POINT, "1"),
                rule(RuleType.APPROVED_ACTION, "1")), "0", "0", false);
        var empty = section(List.of(), null, null, false);
        var progress = answer(answer(answer(WorkflowExecution.start(List.of(single, pair, empty, single)),
                Outcome.PASS), Outcome.PASS), Outcome.PASS);
        var back = WorkflowExecution.command(progress, progress.cursor(), WorkflowExecution.Command.GO_BACK);
        assertEquals(new Cursor(1, 1), back.cursor());
        assertEquals(progress.scores().get(0), back.scores().get(0));
        assertNull(back.scores().get(1));
        assertEquals(List.of(Outcome.PASS), back.outcomes().get(1));
        var revised = answer(back, Outcome.FAIL);
        assertEquals(new Score(d("10"), d("2")), revised.scores().get(1));
        assertEquals(new Cursor(3, 0), revised.cursor());
    }

    @Test
    void holdResumeUsesPinnedPhaseAndPreservesEarlierScores() {
        var earlier = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", false);
        var safety = new Section(List.of(rule(RuleType.INSPECTION_POINT, "1"),
                rule(RuleType.APPROVED_ACTION, "1")), d("0"), d("0"), false, WorkflowPhaseType.SAFETY_CHECK);
        State progress = answer(answer(WorkflowExecution.start(List.of(earlier, safety)), Outcome.PASS), Outcome.FAIL);
        State held = WorkflowExecution.command(progress, progress.cursor(), WorkflowExecution.Command.HOLD);
        assertEquals(Status.ON_HOLD, held.status());
        assertEquals(progress.outcomes(), held.outcomes());
        State resumed = WorkflowExecution.command(held, held.cursor(), WorkflowExecution.Command.RESUME);
        assertEquals(new Cursor(1, 0), resumed.cursor());
        assertEquals(List.of(), resumed.outcomes().get(1));
        assertEquals(progress.scores().get(0), resumed.scores().get(0));
        assertEquals(List.of(Outcome.FAIL), held.outcomes().get(1));
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(progress, progress.cursor(), WorkflowExecution.Command.RESUME));
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(held, held.cursor(), WorkflowExecution.Command.HOLD));
        var inspection = new Section(List.of(rule(RuleType.SAFETY_GATE, "0"),
                rule(RuleType.APPROVED_ACTION, "0")), null, null, false, WorkflowPhaseType.INSPECTION);
        State other = answer(WorkflowExecution.start(List.of(inspection)), Outcome.PASS);
        State resumedOther = WorkflowExecution.command(
                WorkflowExecution.command(other, other.cursor(), WorkflowExecution.Command.HOLD), other.cursor(),
                WorkflowExecution.Command.RESUME);
        assertEquals(other.cursor(), resumedOther.cursor());
        assertEquals(other.outcomes(), resumedOther.outcomes());
    }
    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    private static Rule rule(RuleType type, String weight) {
        return new Rule(type, d(weight), null);
    }

    private static Section section(List<Rule> rules, String scrap, String escalation, boolean allFail) {
        return new Section(rules, scrap == null ? null : d(scrap),
                escalation == null ? null : d(escalation), allFail);
    }

    private static State answer(State state, Outcome outcome) {
        return WorkflowExecution.answer(state, state.cursor(), outcome, false);
    }

    @Test
    void reviewDecisionsCloseBothPrioritiesAndRejectInvalidRequests() {
        var config = List.of(section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", false));
        State start = WorkflowExecution.start(config);
        State escalated = WorkflowExecution.command(start, start.cursor(), WorkflowExecution.Command.TECH_REVIEW);
        for (var decision : WorkflowExecution.Decision.values()) {
            State reviewed = WorkflowExecution.review(escalated, escalated.cursor(), decision, "reason");
            assertEquals(switch (decision) {
                case RESUME -> Status.ON_HOLD;
                case REPAIR -> Status.IN_REPAIR;
                case SCRAP_DEVICE -> Status.SCRAPPED;
                case TERMINATE -> Status.TERMINATED;
            }, reviewed.status());
            assertEquals(escalated.cursor(), reviewed.cursor());
            assertNull(reviewed.priority());
            assertEquals(escalated.outcomes(), reviewed.outcomes());
            assertThrows(IllegalStateException.class,
                    () -> WorkflowExecution.review(reviewed, reviewed.cursor(), decision, "reason"));
        }
        assertThrows(IllegalArgumentException.class,
                () -> WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.RESUME, "  "));
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.review(escalated, new Cursor(1, 0), WorkflowExecution.Decision.RESUME, "reason"));
        State failed = answer(start, Outcome.FAIL);
        State resumed = WorkflowExecution.review(failed, failed.cursor(), WorkflowExecution.Decision.RESUME, "reason");
        assertEquals(List.of(), resumed.outcomes().get(0));
        assertNull(resumed.scores().get(0));
        assertEquals(List.of(Outcome.FAIL), failed.outcomes().get(0));
        assertNotNull(failed.scores().get(0));
    }

    @Test
    void assistanceCommandsPreserveProgressAndRejectStaleOrBlockedRequests() {
        Section first = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", true);
        Section second = section(List.of(rule(RuleType.SAFETY_GATE, "0")), null, null, true);
        State progress = answer(WorkflowExecution.start(List.of(first, second)), Outcome.PASS);
        State escalated = WorkflowExecution.command(progress, progress.cursor(), WorkflowExecution.Command.TECH_REVIEW);
        assertEquals(Status.ESCALATED, escalated.status());
        assertEquals(Priority.NORMAL, escalated.priority());
        assertEquals(progress.cursor(), escalated.cursor());
        assertEquals(progress.outcomes(), escalated.outcomes());
        assertEquals(progress.scores(), escalated.scores());
        assertNull(escalated.intendedDisposition());
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(escalated, escalated.cursor(), WorkflowExecution.Command.TECH_REVIEW));
        assertThrows(IllegalStateException.class, () -> answer(escalated, Outcome.PASS));
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.command(progress, new Cursor(0, 0), WorkflowExecution.Command.TECH_REVIEW));
        assertThrows(NullPointerException.class, () -> WorkflowExecution.command(progress, progress.cursor(), null));
        State completed = answer(progress, Outcome.PASS);
        State pending = WorkflowExecution.answer(progress, progress.cursor(), Outcome.PASS, true);
        State scrapped = answer(WorkflowExecution.start(List.of(first)), Outcome.FAIL);
        for (State blocked : List.of(completed, pending, scrapped)) {
            assertThrows(IllegalStateException.class,
                    () -> WorkflowExecution.command(blocked, blocked.cursor(), WorkflowExecution.Command.TECH_REVIEW));
        }
    }

    @Test
    void resumeAfterSingleRuleFailureClearsOnlyCurrentOutcomeAndRetainsCursor() {
        Rule gate = new Rule(RuleType.SAFETY_GATE, null, Priority.NORMAL, false, null);
        Rule inspection = new Rule(RuleType.INSPECTION_POINT, BigDecimal.ONE, null);
        Section section = new Section(List.of(gate, inspection), d("0"), d("0"), false, WorkflowPhaseType.INSPECTION);
        State start = WorkflowExecution.start(List.of(section));

        State escalated = WorkflowExecution.answer(start, start.cursor(), Outcome.FAIL, false);
        assertEquals(Status.ESCALATED, escalated.status());
        assertEquals(new Cursor(0, 0), escalated.cursor());
        assertEquals(List.of(Outcome.FAIL), escalated.outcomes().get(0));

        State resumed = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.RESUME, "retry");
        assertEquals(Status.ON_HOLD, resumed.status());
        assertEquals(new Cursor(0, 0), resumed.cursor());
        assertEquals(List.of(), resumed.outcomes().get(0));
    }

    @Test
    void resumeAfterSectionScoreFailureResetsCursorToFirstScoredRuleAndClearsFromThatIndex() {
        Rule gate = new Rule(RuleType.SAFETY_GATE, null, Priority.NORMAL, false, null);
        Rule scored1 = new Rule(RuleType.INSPECTION_POINT, BigDecimal.valueOf(5), null);
        Rule scored2 = new Rule(RuleType.INSPECTION_POINT, BigDecimal.valueOf(5), null);
        Section section = new Section(List.of(gate, scored1, scored2), d("5"), d("8"), false, WorkflowPhaseType.INSPECTION);
        State start = WorkflowExecution.start(List.of(section));

        State s1 = WorkflowExecution.answer(start, start.cursor(), Outcome.PASS, false);
        State s2 = WorkflowExecution.answer(s1, s1.cursor(), Outcome.PASS, false);
        State escalated = WorkflowExecution.answer(s2, s2.cursor(), Outcome.FAIL, false);
        assertEquals(Status.ESCALATED, escalated.status());
        assertEquals(new Cursor(0, 2), escalated.cursor());
        assertEquals(List.of(Outcome.PASS, Outcome.PASS, Outcome.FAIL), escalated.outcomes().get(0));
        assertNotNull(escalated.scores().get(0));

        State resumed = WorkflowExecution.review(escalated, escalated.cursor(), WorkflowExecution.Decision.RESUME, "retest section");
        assertEquals(Status.ON_HOLD, resumed.status());
        assertEquals(new Cursor(0, 1), resumed.cursor());
        assertEquals(List.of(Outcome.PASS), resumed.outcomes().get(0));
        assertNull(resumed.scores().get(0));
    }

    @Test
    void skipsEmptyOccurrencesAndKeepsOccurrencesSeparate() {
        Section empty = section(List.of(), null, null, true);
        Section single = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", true);
        List<Section> config = new ArrayList<>(List.of(empty, single, empty, single));
        State start = WorkflowExecution.start(config);
        config.clear();
        assertEquals(new Cursor(1, 0), start.cursor());
        State next = answer(start, Outcome.PASS);
        assertEquals(new Cursor(3, 0), next.cursor());
        assertEquals(List.of(), start.outcomes().get(1));
        State done = answer(next, Outcome.PASS);
        assertEquals(Status.COMPLETED, done.status());
        assertEquals(new Cursor(3, 0), done.cursor());
        assertNotNull(done.scores().get(1));
        assertNotNull(done.scores().get(3));
        assertThrows(UnsupportedOperationException.class, () -> done.outcomes().get(1).clear());
        assertThrows(IllegalArgumentException.class, () -> WorkflowExecution.start(List.of(empty)));
        assertThrows(IllegalStateException.class, () -> answer(done, Outcome.PASS));
        assertThrows(IllegalStateException.class,
                () -> WorkflowExecution.answer(start, new Cursor(3, 0), Outcome.PASS, false));
    }

    @Test
    void safetyFailureImmediatelyEscalatesBeforeSectionScoring() {
        Rule urgent = new Rule(RuleType.SAFETY_GATE, d("10"), Priority.URGENT);
        Section section = section(List.of(rule(RuleType.INSPECTION_POINT, "1"), urgent), "10", "10", true);
        State state = answer(WorkflowExecution.start(List.of(section)), Outcome.FAIL);
        state = WorkflowExecution.answer(state, state.cursor(), Outcome.FAIL, true);
        assertEquals(Status.ESCALATED, state.status());
        assertEquals(Priority.URGENT, state.priority());
        assertEquals(new Cursor(0, 1), state.cursor());
        assertNull(state.scores().get(0));
        assertEquals(List.of(Outcome.FAIL, Outcome.FAIL), state.outcomes().get(0));
    }

    @Test
    void exactCutoffsAndAllFailPrecedence() {
        List<Rule> rules = List.of(rule(RuleType.INSPECTION_POINT, "1"),
                rule(RuleType.APPROVED_ACTION, "2"));
        State state = WorkflowExecution.start(List.of(section(rules, "3.3333333333333333333333333333",
                "3.3333333333333333333333333334", true)));
        state = answer(answer(state, Outcome.PASS), Outcome.FAIL);
        assertEquals(Status.ESCALATED, state.status());
        assertEquals(new Score(d("10"), d("3")), state.scores().get(0));
        State equal = WorkflowExecution.start(List.of(section(rules, "0", "10", true)));
        assertEquals(Status.COMPLETED, answer(answer(equal, Outcome.PASS), Outcome.PASS).status());
        State scrap = WorkflowExecution.start(List.of(section(rules, "0", "0", true)));
        assertEquals(Status.SCRAPPED, answer(answer(scrap, Outcome.FAIL), Outcome.FAIL).status());
        State escalate = WorkflowExecution.start(List.of(section(rules, "0", "0", false)));
        assertEquals(Status.ESCALATED, answer(answer(escalate, Outcome.FAIL), Outcome.FAIL).status());
        State belowScrap = WorkflowExecution.start(List.of(section(rules, "4", "5", false)));
        assertEquals(Status.SCRAPPED, answer(answer(belowScrap, Outcome.PASS), Outcome.FAIL).status());
    }

    @Test
    void nullWeightIsExcludedFromExecutionScores() {
        Rule unscored = new Rule(RuleType.INSPECTION_POINT, null, null);
        State onlyUnscored = WorkflowExecution.start(List.of(section(List.of(unscored), null, null, true)));
        State done = answer(onlyUnscored, Outcome.FAIL);
        assertEquals(Status.COMPLETED, done.status());
        assertNull(done.scores().get(0));

        State mixed = WorkflowExecution.start(List.of(section(List.of(unscored,
                rule(RuleType.APPROVED_ACTION, "2")), "10", "10", true)));
        done = answer(answer(mixed, Outcome.FAIL), Outcome.PASS);
        assertEquals(Status.COMPLETED, done.status());
        assertEquals(new Score(d("20"), d("2")), done.scores().get(0));
    }

    @Test
    void unscoredRulesAndEvidenceGate() {
        Section unscored = section(List.of(rule(RuleType.SAFETY_GATE, "10"),
                rule(RuleType.APPROVED_ACTION, "0")), null, null, true);
        State state = answer(WorkflowExecution.start(List.of(unscored)), Outcome.PASS);
        state = WorkflowExecution.answer(state, state.cursor(), Outcome.FAIL, true);
        assertEquals(Status.PENDING_EVIDENCE, state.status());
        assertEquals(Status.COMPLETED, state.intendedDisposition());
        assertNull(state.scores().get(0));
        Section scored = section(List.of(rule(RuleType.INSPECTION_POINT, "1")), "0", "0", true);
        State initial = WorkflowExecution.start(List.of(scored));
        State pending = WorkflowExecution.answer(initial, initial.cursor(), Outcome.FAIL, true);
        assertEquals(Status.PENDING_EVIDENCE, pending.status());
        assertEquals(Status.SCRAPPED, pending.intendedDisposition());
    }

    @Test
    void rejectsInvalidWeightsAndCutoffs() {
        assertThrows(IllegalArgumentException.class, () -> rule(RuleType.SAFETY_GATE, "-1"));
        assertThrows(IllegalArgumentException.class, () -> rule(RuleType.APPROVED_ACTION, "10.1"));
        List<Rule> scored = List.of(rule(RuleType.INSPECTION_POINT, "1"));
        assertThrows(IllegalArgumentException.class, () -> section(scored, null, null, true));
        assertThrows(IllegalArgumentException.class, () -> section(scored, "5", "4", true));
        assertThrows(IllegalArgumentException.class, () -> section(List.of(), "0", null, true));
    }
}