package nl.saxion.e6.recondition.domain.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import org.junit.jupiter.api.Test;

class WorkflowRehydrationTest {
    @Test
    void replaysTerminationAfterRepairCompletionAtResetCursor() {
        var adapter = adapter();
        var first = cursor("first", "same");
        var current = cursor("second", "next");
        var firstAnswer = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var secondAnswer = new WorkflowRehydration.AnswerEvent(outcome("second", "same", WorkflowOutcome.Answer.PASS));
        var failure = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(current, WorkflowOutcome.Answer.FAIL));
        var review = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.REPAIR,
                WorkflowExecution.Priority.NORMAL, "reviewer", "repair needed", new WorkflowInvalidation(List.of()));
        var complete = new WorkflowRehydration.RepairDecisionEvent(current, WorkflowExecution.RepairDecision.COMPLETE,
                "technician", "fixed", new WorkflowInvalidation(List.of(first, cursor("second", "same"), current)), false);
        var termination = new WorkflowRehydration.TerminationEvent(first, "customer request");
        var history = List.of(firstAnswer, secondAnswer, failure, review, complete, termination);
        var repaired = adapter.rehydrateEvents(history.subList(0, 5), List.of(), WorkflowLifecycle.REPAIRED, first);
        var terminated = adapter.rehydrateEvents(history, List.of(), WorkflowLifecycle.TERMINATED, first);

        assertEquals(WorkflowExecution.Status.REPAIRED, repaired.status());
        assertEquals(first, adapter.identity(repaired.cursor()));
        assertEquals(WorkflowExecution.Status.TERMINATED, terminated.status());
        assertEquals(first, adapter.identity(terminated.cursor()));
        assertEquals(repaired.outcomes(), terminated.outcomes());
        assertEquals(repaired.scores(), terminated.scores());
        assertEquals(List.of(List.of(), List.of(), List.of(), List.of()), terminated.outcomes());
        assertEquals("fixed", complete.justification());
        assertEquals("customer request", termination.justification());
        assertEquals(List.of(firstAnswer, secondAnswer, failure, review, complete, termination), history);
        assertThrows(IllegalArgumentException.class, () -> new WorkflowRehydration.TerminationEvent(first, " "));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(firstAnswer, secondAnswer, failure, review, complete,
                        new WorkflowRehydration.TerminationEvent(current, "stop")), List.of(),
                WorkflowLifecycle.TERMINATED, first));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(firstAnswer, secondAnswer, failure, review, complete, termination,
                        new WorkflowRehydration.CommandEvent(first, WorkflowExecution.Command.RESUME)), List.of(),
                WorkflowLifecycle.TERMINATED, first));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(firstAnswer, secondAnswer, failure, review, complete, termination, firstAnswer), List.of(),
                WorkflowLifecycle.TERMINATED, first));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(firstAnswer, secondAnswer, failure, review, complete, termination, termination), List.of(),
                WorkflowLifecycle.TERMINATED, first));
    }

    @Test
    void replaysRepairDecisionsAndRejectsInvalidHistory() {
        var adapter = adapter();
        var first = cursor("first", "same");
        var current = cursor("second", "same");
        var answer = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var help = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.HELP);
        var review = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.REPAIR,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of()));
        var complete = new WorkflowRehydration.RepairDecisionEvent(current, WorkflowExecution.RepairDecision.COMPLETE,
                "technician", "fixed", new WorkflowInvalidation(List.of(first)), false);
        var base = List.<WorkflowRehydration.Event>of(answer, help, review, complete);
        var repaired = adapter.rehydrateEvents(base, List.of(), WorkflowLifecycle.REPAIRED, first);
        assertEquals(List.of(), repaired.outcomes().get(0));
        var resumed = new java.util.ArrayList<>(base);
        resumed.add(new WorkflowRehydration.CommandEvent(first, WorkflowExecution.Command.RESUME));
        assertEquals(WorkflowExecution.Status.IN_PROGRESS,
                adapter.rehydrateEvents(resumed, List.of(), WorkflowLifecycle.IN_PROGRESS, first).status());
        var terminate = new java.util.ArrayList<>(base);
        terminate.add(new WorkflowRehydration.TerminationEvent(first, "reason"));
        assertEquals(WorkflowExecution.Status.TERMINATED,
                adapter.rehydrateEvents(terminate, List.of(), WorkflowLifecycle.TERMINATED, first).status());
        var cancel = new WorkflowRehydration.RepairDecisionEvent(current, WorkflowExecution.RepairDecision.CANCEL,
                "technician", "cancelled", new WorkflowInvalidation(List.of()), false);
        assertEquals(WorkflowExecution.Status.ON_HOLD, adapter.rehydrateEvents(List.of(answer, help, review, cancel),
                List.of(), WorkflowLifecycle.ON_HOLD, current).status());
        var scrap = new WorkflowRehydration.RepairDecisionEvent(current, WorkflowExecution.RepairDecision.SCRAP_DEVICE,
                "technician", "unrepairable", new WorkflowInvalidation(List.of()), true);
        assertEquals(WorkflowExecution.Status.PENDING_EVIDENCE,
                adapter.rehydrateEvents(List.of(answer, help, review, scrap), List.of(),
                        WorkflowLifecycle.PENDING_EVIDENCE, current).status());
        var bad = new WorkflowRehydration.RepairDecisionEvent(current, WorkflowExecution.RepairDecision.COMPLETE,
                "technician", "fixed", new WorkflowInvalidation(List.of()), false);
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(answer, help, review, bad),
                List.of(), WorkflowLifecycle.REPAIRED, first));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(complete), List.of(),
                WorkflowLifecycle.REPAIRED, first));
    }
    @Test
    void replaysTerminationFromAvailableOpenStates() {
        var adapter = adapter();
        var first = cursor("first", "same");
        var second = cursor("second", "same");
        var last = cursor("second", "next");
        var a = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var b = new WorkflowRehydration.AnswerEvent(outcome("second", "same", WorkflowOutcome.Answer.PASS));
        var help = new WorkflowRehydration.CommandEvent(second, WorkflowExecution.Command.HELP);
        var hold = new WorkflowRehydration.CommandEvent(second, WorkflowExecution.Command.HOLD);
        var repair = new WorkflowRehydration.DecisionEvent(second, WorkflowExecution.Decision.REPAIR,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of()));
        var pending = new WorkflowRehydration.AnswerEvent(outcome("second", "next", WorkflowOutcome.Answer.PASS), true);
        var fail = new WorkflowRehydration.AnswerEvent(outcome("second", "same", WorkflowOutcome.Answer.FAIL));
        var pendingScrap = new WorkflowRehydration.AnswerEvent(outcome("second", "next", WorkflowOutcome.Answer.FAIL), true);
        var histories = List.<List<WorkflowRehydration.Event>>of(List.of(), List.of(a), List.of(a, hold),
                List.of(a, help), List.of(a, help, repair), List.of(a, b, pending), List.of(a, fail, pendingScrap));
        var lifecycles = List.of(WorkflowLifecycle.IN_PROGRESS, WorkflowLifecycle.IN_PROGRESS, WorkflowLifecycle.ON_HOLD,
                WorkflowLifecycle.ESCALATED, WorkflowLifecycle.IN_REPAIR, WorkflowLifecycle.PENDING_EVIDENCE,
                WorkflowLifecycle.PENDING_EVIDENCE);
        var cursors = List.of(first, second, second, second, second, last, last);
        for (int i = 0; i < histories.size(); i++) {
            var before = adapter.rehydrateEvents(histories.get(i), List.of(), lifecycles.get(i), cursors.get(i));
            var events = new java.util.ArrayList<>(histories.get(i));
            var termination = new WorkflowRehydration.TerminationEvent(cursors.get(i), "reason");
            events.add(termination);
            var after = adapter.rehydrateEvents(events, List.of(), WorkflowLifecycle.TERMINATED, cursors.get(i));
            assertEquals(before.outcomes(), after.outcomes());
            assertEquals(before.scores(), after.scores());
            assertNull(after.priority());
            assertNull(after.intendedDisposition());
            events.add(termination);
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(events, List.of(),
                    WorkflowLifecycle.TERMINATED, termination.cursor()));
        }
        assertThrows(IllegalArgumentException.class, () -> new WorkflowRehydration.TerminationEvent(first, " "));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(new WorkflowRehydration.TerminationEvent(second, "reason")), List.of(),
                WorkflowLifecycle.TERMINATED, second));
        var completed = new WorkflowRehydration.AnswerEvent(outcome("second", "next", WorkflowOutcome.Answer.PASS));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(a, b, completed, new WorkflowRehydration.TerminationEvent(last, "reason")), List.of(),
                WorkflowLifecycle.TERMINATED, last));
        var scrapped = new WorkflowRehydration.AnswerEvent(outcome("second", "next", WorkflowOutcome.Answer.FAIL));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(a, fail, scrapped, new WorkflowRehydration.TerminationEvent(last, "reason")), List.of(),
                WorkflowLifecycle.TERMINATED, last));
    }
    @Test
    void replayUndoOfUnansweredScrapAndSafetyResume() {
        var rules = List.of(rule("one", RuleType.INSPECTION_POINT, "0", null),
                rule("two", RuleType.APPROVED_ACTION, "0", null));
        var section = new WorkflowSnapshot.Section("safety", "shared", "safety", WorkflowPhaseType.SAFETY_CHECK,
                rules, null, null, true);
        var adapter = new WorkflowRehydration(new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1, null, new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", null))),
                List.of(section), java.util.Map.of(), false, false));
        var one = cursor("safety", "one");
        var two = cursor("safety", "two");
        var first = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(one, WorkflowOutcome.Answer.PASS));
        var help = new WorkflowRehydration.CommandEvent(two, WorkflowExecution.Command.HELP);
        var scrap = new WorkflowRehydration.DecisionEvent(two, WorkflowExecution.Decision.SCRAP_DEVICE,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of()));
        var undo = new WorkflowRehydration.CommandEvent(two, WorkflowExecution.Command.UNDO);
        var held = adapter.rehydrateEvents(List.of(first, help, scrap, undo), List.of(), WorkflowLifecycle.ON_HOLD, two);
        assertEquals(List.of(WorkflowExecution.Outcome.PASS), held.outcomes().get(0));
        var resume = new WorkflowRehydration.CommandEvent(two, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(one)));
        var resumed = adapter.rehydrateEvents(List.of(first, help, scrap, undo, resume), List.of(),
                WorkflowLifecycle.IN_PROGRESS, one);
        assertEquals(List.of(), resumed.outcomes().get(0));
        var bad = new WorkflowRehydration.CommandEvent(two, WorkflowExecution.Command.UNDO,
                new WorkflowInvalidation(List.of(two)));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, help, scrap, bad),
                List.of(), WorkflowLifecycle.ON_HOLD, two));
    }
    @Test
    void replaysUndoAndResumeWithValidatedInvalidation() {
        var adapter = adapter();
        var first = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var current = cursor("second", "next");
        var undo = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.UNDO,
                new WorkflowInvalidation(List.of(current)));
        for (var answer : WorkflowOutcome.Answer.values()) {
            var middle = new WorkflowRehydration.AnswerEvent(outcome("second", "same", answer));
            var last = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(current, answer));
            var held = adapter.rehydrateEvents(List.of(first, middle, last, undo), List.of(),
                    WorkflowLifecycle.ON_HOLD, current);
            assertEquals(List.of(WorkflowExecution.Outcome.valueOf(answer.name())), held.outcomes().get(3));
            assertNull(held.scores().get(3));
            var resume = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.RESUME);
            var finished = adapter.rehydrateEvents(List.of(first, middle, last, undo, resume,
                    new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(current, answer))),
                    List.of(), answer == WorkflowOutcome.Answer.PASS ? WorkflowLifecycle.COMPLETED
                            : WorkflowLifecycle.SCRAPPED, current);
            assertEquals(answer == WorkflowOutcome.Answer.PASS ? WorkflowExecution.Status.COMPLETED
                    : WorkflowExecution.Status.SCRAPPED, finished.status());
            var bad = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.UNDO,
                    new WorkflowInvalidation(List.of()));
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, middle, last, bad),
                    List.of(), WorkflowLifecycle.ON_HOLD, current));
        }
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(undo), List.of(),
                WorkflowLifecycle.ON_HOLD, current));
    }
    @Test
    void replaysPendingDispositionsAndValidatedResolution() {
        var adapter = adapter();
        var first = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var current = cursor("second", "next");
        for (var answer : WorkflowOutcome.Answer.values()) {
            var middle = new WorkflowRehydration.AnswerEvent(outcome("second", "same", answer));
            var last = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(current, answer), true);
            var disposition = answer == WorkflowOutcome.Answer.PASS
                    ? WorkflowExecution.Status.COMPLETED : WorkflowExecution.Status.SCRAPPED;
            var history = List.of(first, middle, last);
            var pending = adapter.rehydrateEvents(history, List.of(), WorkflowLifecycle.PENDING_EVIDENCE, current);
            assertEquals(disposition, pending.intendedDisposition());
            var resolved = new WorkflowRehydration.EvidenceResolvedEvent(current, disposition);
            var finalState = adapter.rehydrateEvents(List.of(first, middle, last, resolved), List.of(),
                    WorkflowLifecycle.valueOf(disposition.name()), current);
            assertEquals(disposition, finalState.status());
            assertNull(finalState.intendedDisposition());
            var wrong = new WorkflowRehydration.EvidenceResolvedEvent(current,
                    disposition == WorkflowExecution.Status.COMPLETED
                            ? WorkflowExecution.Status.SCRAPPED : WorkflowExecution.Status.COMPLETED);
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                    List.of(first, middle, last, wrong), List.of(), WorkflowLifecycle.COMPLETED, current));
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                    List.of(first, middle, last, resolved, resolved), List.of(),
                    WorkflowLifecycle.valueOf(disposition.name()), current));
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                    List.of(first, middle, last, new WorkflowRehydration.EvidenceResolvedEvent(
                            cursor("second", "same"), disposition)), List.of(), WorkflowLifecycle.COMPLETED, current));
        }
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS), true)),
                List.of(), WorkflowLifecycle.IN_PROGRESS, cursor("second", "same")));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(
                List.of(new WorkflowRehydration.EvidenceResolvedEvent(cursor("first", "same"),
                        WorkflowExecution.Status.SCRAPPED)), List.of(), WorkflowLifecycle.SCRAPPED, cursor("first", "same")));
    }

    @Test
    void replaysPendingReviewScrapAndPreservesSafetyPrecedence() {
        var adapter = adapter();
        var current = cursor("first", "same");
        var hazard = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(current, WorkflowOutcome.Answer.FAIL));
        var review = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.SCRAP_DEVICE,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of()), true);
        var pending = adapter.rehydrateEvents(List.of(hazard, review), List.of(), WorkflowLifecycle.PENDING_EVIDENCE, current);
        assertEquals(WorkflowExecution.Status.SCRAPPED, pending.intendedDisposition());
        var resolved = new WorkflowRehydration.EvidenceResolvedEvent(current, WorkflowExecution.Status.SCRAPPED);
        assertEquals(WorkflowExecution.Status.SCRAPPED, adapter.rehydrateEvents(List.of(hazard, review, resolved),
                List.of(), WorkflowLifecycle.SCRAPPED, current).status());
        var invalid = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(current, WorkflowOutcome.Answer.FAIL), true);
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(invalid), List.of(),
                WorkflowLifecycle.ESCALATED, current));
        var badReview = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.REPAIR,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of()), true);
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(hazard, badReview), List.of(),
                WorkflowLifecycle.IN_REPAIR, current));
    }
    @Test
    void replaysRepeatedGoBackWithOccurrenceAwareInvalidations() {
        var adapter = adapter();
        var first = cursor("first", "same");
        var second = cursor("second", "same");
        var next = cursor("second", "next");
        var a = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(first, WorkflowOutcome.Answer.PASS));
        var b = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(second, WorkflowOutcome.Answer.PASS));
        var back = new WorkflowRehydration.CommandEvent(next, WorkflowExecution.Command.GO_BACK,
                new WorkflowInvalidation(List.of(second)));
        var backAgain = new WorkflowRehydration.CommandEvent(second, WorkflowExecution.Command.GO_BACK,
                new WorkflowInvalidation(List.of(first)));
        var state = adapter.rehydrateEvents(List.of(a, b, back, backAgain, a, b), List.of(),
                WorkflowLifecycle.IN_PROGRESS, next);
        assertEquals(List.of(WorkflowExecution.Outcome.PASS), state.outcomes().get(1));
        assertEquals(List.of(WorkflowExecution.Outcome.PASS), state.outcomes().get(3));
        var wrong = new WorkflowRehydration.CommandEvent(next, WorkflowExecution.Command.GO_BACK,
                new WorkflowInvalidation(List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(a, b, wrong),
                List.of(), WorkflowLifecycle.IN_PROGRESS, second));
        var missing = new WorkflowRehydration.CommandEvent(next, WorkflowExecution.Command.GO_BACK);
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(a, b, missing),
                List.of(), WorkflowLifecycle.IN_PROGRESS, second));
        var extra = new WorkflowRehydration.CommandEvent(next, WorkflowExecution.Command.GO_BACK,
                new WorkflowInvalidation(List.of(first, second)));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(a, b, extra),
                List.of(), WorkflowLifecycle.IN_PROGRESS, second));
        var atStart = new WorkflowRehydration.CommandEvent(first, WorkflowExecution.Command.GO_BACK);
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(atStart),
                List.of(), WorkflowLifecycle.IN_PROGRESS, first));
    }

    @Test
    void replaysHoldResumeWithExactInvalidationIdentities() {
        var rules = List.of(rule("one", RuleType.INSPECTION_POINT, "0", null),
                rule("two", RuleType.SAFETY_GATE, "0", WorkflowSnapshot.HazardousAnswer.YES),
                rule("three", RuleType.APPROVED_ACTION, "0", null));
        var safety = new WorkflowSnapshot.Section("safety", "shared", "safety", WorkflowPhaseType.SAFETY_CHECK,
                rules, null, null, true);
        var adapter = new WorkflowRehydration(new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1, null, new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", null))),
                List.of(safety), java.util.Map.of(), false, false));
        var one = cursor("safety", "one");
        var two = cursor("safety", "two");
        var three = cursor("safety", "three");
        var a = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(one, WorkflowOutcome.Answer.PASS));
        var b = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(two, WorkflowOutcome.Answer.PASS));
        var hold = new WorkflowRehydration.CommandEvent(three, WorkflowExecution.Command.HOLD);
        var resume = new WorkflowRehydration.CommandEvent(three, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(one, two)));
        var state = adapter.rehydrateEvents(List.of(a, b, hold, resume, a), List.of(),
                WorkflowLifecycle.IN_PROGRESS, two);
        assertEquals(List.of(WorkflowExecution.Outcome.PASS), state.outcomes().get(0));
        var reordered = new WorkflowRehydration.CommandEvent(three, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(two, one)));
        assertEquals(List.of(), adapter.rehydrateEvents(List.of(a, b, hold, reordered),
                List.of(), WorkflowLifecycle.IN_PROGRESS, one).outcomes().get(0));
        var wrong = new WorkflowRehydration.CommandEvent(three, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(two, three)));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(a, b, hold, wrong),
                List.of(), WorkflowLifecycle.IN_PROGRESS, one));
        var badHold = new WorkflowRehydration.CommandEvent(three, WorkflowExecution.Command.HOLD,
                new WorkflowInvalidation(List.of(one)));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(a, b, badHold),
                List.of(), WorkflowLifecycle.ON_HOLD, three));
        var missing = new WorkflowRehydration.CommandEvent(three, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(one)));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(a, b, hold, missing),
                List.of(), WorkflowLifecycle.IN_PROGRESS, one));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(a, b, resume),
                List.of(), WorkflowLifecycle.IN_PROGRESS, one));
    }

    @Test
    void reviewThenResumeSafetyPhaseInvalidatesOnlyStillActiveAnswers() {
        var rules = List.of(rule("one", RuleType.INSPECTION_POINT, "0", null),
                rule("two", RuleType.SAFETY_GATE, "0", WorkflowSnapshot.HazardousAnswer.YES));
        var section = new WorkflowSnapshot.Section("safety", "shared", "safety", WorkflowPhaseType.SAFETY_CHECK,
                rules, null, null, true);
        var adapter = new WorkflowRehydration(new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1, null, new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", null))),
                List.of(section), java.util.Map.of(), false, false));
        var one = cursor("safety", "one");
        var two = cursor("safety", "two");
        var first = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(one, WorkflowOutcome.Answer.PASS));
        var failure = new WorkflowRehydration.AnswerEvent(new WorkflowOutcome(two, WorkflowOutcome.Answer.FAIL));
        var review = new WorkflowRehydration.DecisionEvent(two, WorkflowExecution.Decision.RESUME,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of(two)));
        var resume = new WorkflowRehydration.CommandEvent(two, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(one)));
        var state = adapter.rehydrateEvents(List.of(first, failure, review, resume), List.of(),
                WorkflowLifecycle.IN_PROGRESS, one);
        assertEquals(List.of(), state.outcomes().get(0));
        var invalid = new WorkflowRehydration.CommandEvent(two, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(one, two)));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, failure, review, invalid),
                List.of(), WorkflowLifecycle.IN_PROGRESS, one));
    }

    @Test
    void nonSafetyResumePreservesProgressAndRejectsInvalidation() {
        var adapter = adapter();
        var first = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var next = new WorkflowRehydration.AnswerEvent(outcome("second", "same", WorkflowOutcome.Answer.PASS));
        var current = cursor("second", "next");
        var hold = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.HOLD);
        var resume = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.RESUME);
        var state = adapter.rehydrateEvents(List.of(first, next, hold, resume), List.of(),
                WorkflowLifecycle.IN_PROGRESS, current);
        assertEquals(List.of(WorkflowExecution.Outcome.PASS), state.outcomes().get(3));
        var invalid = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.RESUME,
                new WorkflowInvalidation(List.of(cursor("second", "same"))));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, next, hold, invalid),
                List.of(), WorkflowLifecycle.IN_PROGRESS, current));
    }
    private static WorkflowSnapshot.Rule rule(String id, RuleType type, String weight,
                                               WorkflowSnapshot.HazardousAnswer hazardous) {
        return new WorkflowSnapshot.Rule(id, type, id, null, new BigDecimal(weight), hazardous,
                type == RuleType.SAFETY_GATE ? WorkflowSnapshot.EscalationPriority.URGENT : null);
    }

    private static WorkflowSnapshot.Section section(String id, List<WorkflowSnapshot.Rule> rules,
                                                     String scrap, String escalation) {
        return new WorkflowSnapshot.Section(id, "shared", id, WorkflowPhaseType.INSPECTION, rules,
                scrap == null ? null : new BigDecimal(scrap),
                escalation == null ? null : new BigDecimal(escalation), true);
    }

    private static WorkflowRehydration adapter() {
        var empty = section("empty", List.of(), null, null);
        var safety = rule("same", RuleType.SAFETY_GATE, "10", WorkflowSnapshot.HazardousAnswer.NO);
        var first = section("first", List.of(safety), null, null);
        var second = section("second", List.of(rule("same", RuleType.INSPECTION_POINT, "1", null),
                rule("next", RuleType.APPROVED_ACTION, "2", null)), "3.3333333333333333333333333333",
                "3.3333333333333333333333333334");
        return new WorkflowRehydration(new WorkflowSnapshot(3, List.of(new WorkflowSnapshot.SourceConfiguration(1L, 1, null, new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", null))),
                List.of(empty, first, emptySection(), second), java.util.Map.of(), false, false));
    }

    private static WorkflowSnapshot.Section emptySection() {
        return section("empty2", List.of(), null, null);
    }

    private static WorkflowCursor cursor(String section, String rule) {
        return new WorkflowCursor(section, rule);
    }

    private static WorkflowOutcome outcome(String section, String rule, WorkflowOutcome.Answer answer) {
        return new WorkflowOutcome(cursor(section, rule), answer);
    }

    @Test
    void replaysReviewDecisionsWithOrderedOccurrenceSpecificInvalidations() {
        var adapter = adapter();
        var first = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var second = new WorkflowRehydration.AnswerEvent(outcome("second", "same", WorkflowOutcome.Answer.PASS));
        var last = new WorkflowRehydration.AnswerEvent(outcome("second", "next", WorkflowOutcome.Answer.FAIL));
        var current = cursor("second", "next");
        for (var decision : WorkflowExecution.Decision.values()) {
            var invalidation = new WorkflowInvalidation(decision == WorkflowExecution.Decision.RESUME
                    ? List.of(current) : List.of());
            var review = new WorkflowRehydration.DecisionEvent(current, decision, WorkflowExecution.Priority.NORMAL,
                    "reviewer", "reason", invalidation);
            var status = switch (decision) {
                case RESUME -> WorkflowLifecycle.ON_HOLD;
                case REPAIR -> WorkflowLifecycle.IN_REPAIR;
                case SCRAP_DEVICE -> WorkflowLifecycle.SCRAPPED;
                case TERMINATE -> WorkflowLifecycle.TERMINATED;
            };
            var state = adapter.rehydrateEvents(List.of(first, second, last, review), List.of(), status, current);
            assertNull(state.priority());
            assertEquals(List.of(WorkflowExecution.Outcome.PASS), state.outcomes().get(1));
            assertEquals(decision == WorkflowExecution.Decision.RESUME ? List.of(WorkflowExecution.Outcome.PASS)
                    : List.of(WorkflowExecution.Outcome.PASS, WorkflowExecution.Outcome.FAIL), state.outcomes().get(3));
            if (decision == WorkflowExecution.Decision.RESUME) {
                assertNull(state.scores().get(3));
            }
            assertThrows(IllegalArgumentException.class,
                    () -> adapter.rehydrateEvents(List.of(first, second, last, review, review), List.of(), status, current));
        }
        var invalid = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.RESUME,
                WorkflowExecution.Priority.NORMAL, "reviewer", "reason", new WorkflowInvalidation(List.of(cursor("first", "same"))));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, second, last, invalid),
                List.of(), WorkflowLifecycle.ON_HOLD, current));
    }

    @Test
    void replaysUrgentSafetyAndUnansweredCommandDecisions() {
        var adapter = adapter();
        var current = cursor("first", "same");
        var safety = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.FAIL));
        for (var decision : WorkflowExecution.Decision.values()) {
            var event = new WorkflowRehydration.DecisionEvent(current, decision, WorkflowExecution.Priority.URGENT,
                    "reviewer", "reason", new WorkflowInvalidation(decision == WorkflowExecution.Decision.RESUME
                    ? List.of(current) : List.of()));
            var lifecycle = switch (decision) {
                case RESUME -> WorkflowLifecycle.ON_HOLD;
                case REPAIR -> WorkflowLifecycle.IN_REPAIR;
                case SCRAP_DEVICE -> WorkflowLifecycle.SCRAPPED;
                case TERMINATE -> WorkflowLifecycle.TERMINATED;
            };
            assertNull(adapter.rehydrateEvents(List.of(safety, event), List.of(), lifecycle, current).priority());
        }
        var review = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.RESUME,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of(current)));
        var state = adapter.rehydrateEvents(List.of(safety, review), List.of(), WorkflowLifecycle.ON_HOLD, current);
        assertEquals(List.of(), state.outcomes().get(1));
        var command = new WorkflowRehydration.CommandEvent(current, WorkflowExecution.Command.HELP);
        var unanswered = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.RESUME,
                WorkflowExecution.Priority.URGENT, "reviewer", "reason", new WorkflowInvalidation(List.of()));
        assertEquals(state.outcomes(), adapter.rehydrateEvents(List.of(command, unanswered), List.of(),
                WorkflowLifecycle.ON_HOLD, current).outcomes());
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(command, review), List.of(),
                WorkflowLifecycle.ON_HOLD, current));
        var wrongPriority = new WorkflowRehydration.DecisionEvent(current, WorkflowExecution.Decision.RESUME,
                WorkflowExecution.Priority.NORMAL, "reviewer", "reason", new WorkflowInvalidation(List.of()));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(command, wrongPriority),
                List.of(), WorkflowLifecycle.ON_HOLD, current));
        assertThrows(IllegalArgumentException.class, () -> new WorkflowRehydration.DecisionEvent(current,
                WorkflowExecution.Decision.RESUME, WorkflowExecution.Priority.URGENT, "reviewer", " ",
                new WorkflowInvalidation(List.of())));
    }

    @Test
    void replaysOrderedAssistanceAndRejectsInvalidEvents() {
        var adapter = adapter();
        var first = new WorkflowRehydration.AnswerEvent(outcome("first", "same", WorkflowOutcome.Answer.PASS));
        var current = cursor("second", "same");
        for (var command : List.of(WorkflowExecution.Command.HELP, WorkflowExecution.Command.TECH_REVIEW)) {
            var request = new WorkflowRehydration.CommandEvent(current, command);
            var initialCursor = cursor("first", "same");
            var initial = adapter.rehydrateEvents(List.of(new WorkflowRehydration.CommandEvent(initialCursor, command)),
                    List.of(), WorkflowLifecycle.ESCALATED, initialCursor);
            assertEquals(List.of(), initial.outcomes().get(1));
            assertEquals(initialCursor, adapter.identity(initial.cursor()));
            var state = adapter.rehydrateEvents(List.of(first, request), List.of(),
                    WorkflowLifecycle.ESCALATED, current);
            assertEquals(command == WorkflowExecution.Command.HELP ? WorkflowExecution.Priority.URGENT
                    : WorkflowExecution.Priority.NORMAL, state.priority());
            assertEquals(List.of(WorkflowExecution.Outcome.PASS), state.outcomes().get(1));
            assertEquals(List.of(), state.outcomes().get(3));
            assertEquals(current, adapter.identity(state.cursor()));
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, request, request),
                    List.of(), WorkflowLifecycle.ESCALATED, current));
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, request,
                    new WorkflowRehydration.AnswerEvent(outcome("second", "same", WorkflowOutcome.Answer.PASS))),
                    List.of(), WorkflowLifecycle.ESCALATED, current));
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(first, request),
                    List.of(), WorkflowLifecycle.IN_PROGRESS, current));
            assertThrows(IllegalArgumentException.class, () -> adapter.rehydrateEvents(List.of(request),
                    List.of(), WorkflowLifecycle.ESCALATED, current));
        }
        assertThrows(NullPointerException.class, () -> new WorkflowRehydration.CommandEvent(current, null));
        assertThrows(NullPointerException.class, () -> new WorkflowRehydration.CommandEvent(null,
                WorkflowExecution.Command.HELP));
        assertThrows(NullPointerException.class, () -> new WorkflowRehydration.AnswerEvent(null));
    }

    @Test
    void replayPreservesOccurrencesOrderAndExactScore() {
        var adapter = adapter();
        assertEquals(cursor("first", "same"), adapter.identity(adapter.start().cursor()));
        assertEquals(new WorkflowExecution.Cursor(3, 0), adapter.position(cursor("second", "same")));
        assertThrows(IllegalArgumentException.class, () -> adapter.position(cursor("first", "next")));
        var history = List.of(outcome("first", "same", WorkflowOutcome.Answer.PASS),
                outcome("second", "same", WorkflowOutcome.Answer.PASS),
                outcome("second", "next", WorkflowOutcome.Answer.FAIL));
        var partial = adapter.rehydrate(history.subList(0, 1), List.of(), WorkflowLifecycle.IN_PROGRESS,
                cursor("second", "same"));
        assertEquals(List.of(WorkflowExecution.Outcome.PASS), partial.outcomes().get(1));
        assertNull(partial.scores().get(1));
        var state = adapter.rehydrate(history, List.of(), WorkflowLifecycle.ESCALATED, cursor("second", "next"));
        assertEquals(new WorkflowExecution.Score(BigDecimal.TEN, new BigDecimal("3")), state.scores().get(3));
        assertEquals(WorkflowExecution.Priority.NORMAL, state.priority());
    }

    @Test
    void mapsSafetyAnswersAndReplaysImmediateEscalation() {
        var adapter = adapter();
        var current = cursor("first", "same");
        assertEquals(WorkflowOutcome.Answer.FAIL, adapter.safetyAnswer(current, WorkflowSnapshot.HazardousAnswer.NO));
        assertEquals(WorkflowOutcome.Answer.PASS, adapter.safetyAnswer(current, WorkflowSnapshot.HazardousAnswer.YES));
        var state = adapter.rehydrate(List.of(outcome("first", "same", WorkflowOutcome.Answer.FAIL)), List.of(),
                WorkflowLifecycle.ESCALATED, current);
        assertEquals(WorkflowExecution.Priority.URGENT, state.priority());
        assertNull(state.scores().get(1));
        assertThrows(IllegalArgumentException.class,
                () -> adapter.safetyAnswer(cursor("second", "same"), WorkflowSnapshot.HazardousAnswer.YES));
        assertThrows(IllegalArgumentException.class,
                () -> adapter.safetyAnswer(cursor("missing", "same"), WorkflowSnapshot.HazardousAnswer.YES));
    }

    @Test
    void replaysCompletedAndScrappedAndRejectsAnswersAfterDisposition() {
        var adapter = adapter();
        var first = outcome("first", "same", WorkflowOutcome.Answer.PASS);
        var pass = outcome("second", "same", WorkflowOutcome.Answer.PASS);
        var fail = outcome("second", "same", WorkflowOutcome.Answer.FAIL);
        var lastPass = outcome("second", "next", WorkflowOutcome.Answer.PASS);
        var lastFail = outcome("second", "next", WorkflowOutcome.Answer.FAIL);
        var lastCursor = cursor("second", "next");
        assertEquals(WorkflowExecution.Status.COMPLETED, adapter.rehydrate(List.of(first, pass, lastPass),
                List.of(), WorkflowLifecycle.COMPLETED, lastCursor).status());
        assertEquals(WorkflowExecution.Status.SCRAPPED, adapter.rehydrate(List.of(first, fail, lastFail),
                List.of(), WorkflowLifecycle.SCRAPPED, lastCursor).status());
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrate(List.of(first, fail, lastFail, lastPass),
                List.of(), WorkflowLifecycle.SCRAPPED, lastCursor));
    }

    @Test
    void rejectsGapsDuplicatesReorderingInvalidationsAndInconsistentState() {
        var adapter = adapter();
        var first = outcome("first", "same", WorkflowOutcome.Answer.PASS);
        var second = outcome("second", "same", WorkflowOutcome.Answer.PASS);
        var cursor = cursor("second", "same");
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrate(List.of(second), List.of(),
                WorkflowLifecycle.IN_PROGRESS, cursor));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrate(List.of(first, first), List.of(),
                WorkflowLifecycle.IN_PROGRESS, cursor));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrate(List.of(first),
                List.of(new WorkflowInvalidation(List.of(cursor))), WorkflowLifecycle.IN_PROGRESS, cursor));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrate(List.of(first), List.of(),
                WorkflowLifecycle.COMPLETED, cursor));
        assertThrows(IllegalArgumentException.class, () -> adapter.rehydrate(List.of(first), List.of(),
                WorkflowLifecycle.IN_PROGRESS, cursor("first", "same")));
        for (var lifecycle : List.of(WorkflowLifecycle.ON_HOLD, WorkflowLifecycle.IN_REPAIR,
                WorkflowLifecycle.REPAIRED, WorkflowLifecycle.PENDING_EVIDENCE, WorkflowLifecycle.TERMINATED,
                WorkflowLifecycle.FAILED)) {
            assertThrows(IllegalArgumentException.class,
                    () -> adapter.rehydrate(List.of(), List.of(), lifecycle, cursor("first", "same")));
        }
        assertThrows(IllegalArgumentException.class, () -> adapter.identity(new WorkflowExecution.Cursor(0, 0)));
    }
}