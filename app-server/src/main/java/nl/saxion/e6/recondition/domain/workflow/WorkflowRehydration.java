package nl.saxion.e6.recondition.domain.workflow;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;

/** Identity-aware adapter for replaying the linear execution path. */
public final class WorkflowRehydration {
    public sealed interface Event permits AnswerEvent, CommandEvent, DecisionEvent, RepairDecisionEvent, EvidenceResolvedEvent, TerminationEvent {
        WorkflowCursor cursor();
    }

    public record AnswerEvent(WorkflowOutcome outcome, boolean outstandingDispositionEvidence) implements Event {
        public AnswerEvent(WorkflowOutcome outcome) {
            this(outcome, false);
        }
        public AnswerEvent {
            Objects.requireNonNull(outcome);
        }

        @Override
        public WorkflowCursor cursor() {
            return outcome.cursor();
        }
    }

    public record CommandEvent(WorkflowCursor cursor, WorkflowExecution.Command command,
                               WorkflowInvalidation invalidation) implements Event {
        public CommandEvent(WorkflowCursor cursor, WorkflowExecution.Command command) {
            this(cursor, command, new WorkflowInvalidation(List.of()));
        }

        public CommandEvent {
            Objects.requireNonNull(cursor);
            Objects.requireNonNull(command);
            Objects.requireNonNull(invalidation);
        }
    }

    public record DecisionEvent(WorkflowCursor cursor, WorkflowExecution.Decision decision,
                                WorkflowExecution.Priority priority, String actor, String justification,
                                WorkflowInvalidation invalidation, boolean outstandingDispositionEvidence) implements Event {
        public DecisionEvent(WorkflowCursor cursor, WorkflowExecution.Decision decision,
                             WorkflowExecution.Priority priority, String actor, String justification,
                             WorkflowInvalidation invalidation) {
            this(cursor, decision, priority, actor, justification, invalidation, false);
        }
        public DecisionEvent {
            Objects.requireNonNull(cursor);
            Objects.requireNonNull(decision);
            Objects.requireNonNull(priority);
            Objects.requireNonNull(invalidation);
            if (actor == null || actor.isBlank() || justification == null || justification.isBlank()) {
                throw new IllegalArgumentException("Actor and justification are required");
            }
        }
    }

    public record TerminationEvent(WorkflowCursor cursor, String justification) implements Event {
        public TerminationEvent {
            Objects.requireNonNull(cursor);
            if (justification == null || justification.isBlank()) {
                throw new IllegalArgumentException("Justification is required");
            }
        }
    }

    public record RepairDecisionEvent(WorkflowCursor cursor, WorkflowExecution.RepairDecision decision,
                                      String actor, String justification, WorkflowInvalidation invalidation,
                                      boolean outstandingDispositionEvidence) implements Event {
        public RepairDecisionEvent {
            Objects.requireNonNull(cursor);
            Objects.requireNonNull(decision);
            Objects.requireNonNull(invalidation);
            if (actor == null || actor.isBlank() || justification == null || justification.isBlank()) {
                throw new IllegalArgumentException("Actor and justification are required");
            }
        }
    }

    /** Records that all requirements for the pending disposition were satisfied or waived. */
    public record EvidenceResolvedEvent(WorkflowCursor cursor, WorkflowExecution.Status disposition) implements Event {
        public EvidenceResolvedEvent {
            Objects.requireNonNull(cursor);
            if (disposition != WorkflowExecution.Status.COMPLETED && disposition != WorkflowExecution.Status.SCRAPPED) {
                throw new IllegalArgumentException("Invalid disposition");
            }
        }
    }

    private final WorkflowSnapshot snapshot;
    private final List<WorkflowExecution.Section> sections;

    public WorkflowRehydration(WorkflowSnapshot snapshot) {
        this.snapshot = Objects.requireNonNull(snapshot);
        this.sections = snapshot.sections().stream().map(section -> new WorkflowExecution.Section(
                section.rules().stream().map(rule -> new WorkflowExecution.Rule(
                        WorkflowExecution.RuleType.valueOf(rule.type().name()), rule.weight(),
                        rule.safetyPriority() == null ? null
                                : WorkflowExecution.Priority.valueOf(rule.safetyPriority().name()),
                        rule.scrapOnFailure(), rule.handlingInstructions())).toList(),
                section.scrapCutoff(), section.escalationCutoff(), section.scrapOnAllScoredRulesFail(),
                section.phase())).toList();
    }

    /** The caller must have rejected evidence-requiring configurations before starting the job. */
    public WorkflowExecution.State start() {
        return WorkflowExecution.start(sections);
    }

    public WorkflowCursor identity(WorkflowExecution.Cursor cursor) {
        Objects.requireNonNull(cursor);
        if (cursor.section() < 0 || cursor.section() >= snapshot.sections().size()) {
            throw new IllegalArgumentException("Unknown section position");
        }
        var section = snapshot.sections().get(cursor.section());
        if (cursor.rule() < 0 || cursor.rule() >= section.rules().size()) {
            throw new IllegalArgumentException("Unknown rule position");
        }
        return new WorkflowCursor(section.occurrenceId(), section.rules().get(cursor.rule()).ruleId());
    }

    public WorkflowExecution.Cursor position(WorkflowCursor identity) {
        Objects.requireNonNull(identity);
        for (int s = 0; s < snapshot.sections().size(); s++) {
            var section = snapshot.sections().get(s);
            if (section.occurrenceId().equals(identity.occurrenceId())) {
                for (int r = 0; r < section.rules().size(); r++) {
                    if (section.rules().get(r).ruleId().equals(identity.ruleId())) {
                        return new WorkflowExecution.Cursor(s, r);
                    }
                }
                break;
            }
        }
        throw new IllegalArgumentException("Unknown rule identity");
    }

    /** Maps the operator-facing safety answer using the pinned rule, not a default. */
    public WorkflowOutcome.Answer safetyAnswer(WorkflowCursor cursor, WorkflowSnapshot.HazardousAnswer answer) {
        Objects.requireNonNull(answer);
        var position = position(cursor);
        var rule = snapshot.sections().get(position.section()).rules().get(position.rule());
        if (rule.type() != nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE) {
            throw new IllegalArgumentException("Not a safety rule");
        }
        return rule.hazardousAnswer() == answer ? WorkflowOutcome.Answer.FAIL : WorkflowOutcome.Answer.PASS;
    }

    /** Replays answer-only history; callers must reject other events before invoking this method. */
    public WorkflowExecution.State rehydrate(List<WorkflowOutcome> outcomes, List<WorkflowInvalidation> invalidations,
                                              WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
        return rehydrateEvents(List.copyOf(outcomes).stream().map(AnswerEvent::new).toList(),
                invalidations, lifecycle, cursor);
    }

    /** Replays ordered events, including pending dispositions and their resolution. */
    public WorkflowExecution.State rehydrateEvents(List<? extends Event> events,
                                                    List<WorkflowInvalidation> invalidations,
                                                    WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
        Objects.requireNonNull(lifecycle);
        Objects.requireNonNull(cursor);
        if (List.copyOf(invalidations).stream().anyMatch(invalidation -> !invalidation.rules().isEmpty())) {
            throw new IllegalArgumentException("Invalidations are not supported");
        }
        if (lifecycle != WorkflowLifecycle.IN_PROGRESS && lifecycle != WorkflowLifecycle.ESCALATED
                && lifecycle != WorkflowLifecycle.COMPLETED && lifecycle != WorkflowLifecycle.SCRAPPED
                && lifecycle != WorkflowLifecycle.ON_HOLD && lifecycle != WorkflowLifecycle.IN_REPAIR
                && lifecycle != WorkflowLifecycle.REPAIRED
                && lifecycle != WorkflowLifecycle.TERMINATED && lifecycle != WorkflowLifecycle.PENDING_EVIDENCE) {
            throw new IllegalArgumentException("Unsupported lifecycle");
        }
        var state = start();
        for (var event : List.copyOf(events)) {
            if (!identity(state.cursor()).equals(event.cursor())) {
                throw new IllegalArgumentException("Inconsistent event history");
            }
            if (event instanceof AnswerEvent answer) {
                if (state.status() != WorkflowExecution.Status.IN_PROGRESS) {
                    throw new IllegalArgumentException("Inconsistent event history");
                }
                state = WorkflowExecution.answer(state, state.cursor(),
                        WorkflowExecution.Outcome.valueOf(answer.outcome().answer().name()),
                        answer.outstandingDispositionEvidence());
                if (answer.outstandingDispositionEvidence() && state.status() != WorkflowExecution.Status.PENDING_EVIDENCE) {
                    throw new IllegalArgumentException("Evidence flag without disposition");
                }
            } else if (event instanceof CommandEvent command) {
                if (command.command() == WorkflowExecution.Command.UNDO
                        ? state.status() != WorkflowExecution.Status.COMPLETED
                            && state.status() != WorkflowExecution.Status.SCRAPPED
                        : command.command() == WorkflowExecution.Command.RESUME
                            ? state.status() != WorkflowExecution.Status.ON_HOLD && state.status() != WorkflowExecution.Status.REPAIRED
                            : state.status() != WorkflowExecution.Status.IN_PROGRESS) {
                    throw new IllegalArgumentException("Inconsistent event history");
                }
                List<WorkflowCursor> expected = new ArrayList<>();
                int currentSection = state.cursor().section();
                WorkflowExecution.State nextState;
                try {
                    nextState = WorkflowExecution.command(state, state.cursor(), command.command());
                } catch (IllegalStateException ex) {
                    throw new IllegalArgumentException("Inconsistent command history", ex);
                }
                if (command.command() == WorkflowExecution.Command.UNDO) {
                    if (state.outcomes().get(currentSection).size() > state.cursor().rule()) {
                        expected.add(event.cursor());
                    }
                } else if (command.command() == WorkflowExecution.Command.RESUME
                        && snapshot.sections().get(currentSection).phase() == WorkflowPhaseType.SAFETY_CHECK) {
                    for (int s = currentSection; s < state.outcomes().size(); s++) {
                        for (int r = 0; r < state.outcomes().get(s).size(); r++) {
                            expected.add(identity(new WorkflowExecution.Cursor(s, r)));
                        }
                    }
                } else if (command.command() == WorkflowExecution.Command.GO_BACK) {
                    for (int s = nextState.cursor().section(); s < state.outcomes().size(); s++) {
                        int first = s == nextState.cursor().section() ? nextState.cursor().rule() : 0;
                        for (int r = first; r < state.outcomes().get(s).size(); r++) {
                            expected.add(identity(new WorkflowExecution.Cursor(s, r)));
                        }
                    }
                }
                if (command.invalidation().rules().size() != expected.size()
                        || !new java.util.HashSet<>(command.invalidation().rules()).equals(new java.util.HashSet<>(expected))) {
                    throw new IllegalArgumentException("Inconsistent command invalidation");
                }
                state = nextState;
            } else if (event instanceof DecisionEvent decision) {
                if (state.status() != WorkflowExecution.Status.ESCALATED || state.priority() != decision.priority()) {
                    throw new IllegalArgumentException("Inconsistent escalation");
                }
                var active = state.outcomes().get(state.cursor().section());
                List<WorkflowCursor> expected;
                if (decision.decision() == WorkflowExecution.Decision.RESUME) {
                    if (state.escalationCause() == WorkflowExecution.EscalationCause.SECTION_SCORE) {
                        expected = new ArrayList<>();
                        int firstScoredRule = -1;
                        var rules = snapshot.sections().get(state.cursor().section()).rules();
                        for (int i = 0; i < rules.size(); i++) {
                            if (rules.get(i).type() != nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE
                                    && rules.get(i).weight() != null && rules.get(i).weight().signum() > 0) {
                                firstScoredRule = i;
                                break;
                            }
                        }
                        if (firstScoredRule >= 0) {
                            for (int r = firstScoredRule; r < active.size(); r++) {
                                expected.add(identity(new WorkflowExecution.Cursor(state.cursor().section(), r)));
                            }
                        }
                    } else if (active.size() > state.cursor().rule()) {
                        expected = List.of(event.cursor());
                    } else {
                        expected = List.of();
                    }
                } else {
                    expected = List.of();
                }
                if (!decision.invalidation().rules().equals(expected)) {
                    throw new IllegalArgumentException("Inconsistent decision invalidation");
                }
                state = WorkflowExecution.review(state, state.cursor(), decision.decision(), decision.justification(),
                        decision.outstandingDispositionEvidence());
                if (decision.outstandingDispositionEvidence() && state.status() != WorkflowExecution.Status.PENDING_EVIDENCE) {
                    throw new IllegalArgumentException("Evidence flag without disposition");
                }
            } else if (event instanceof RepairDecisionEvent repair) {
                if (state.status() != WorkflowExecution.Status.IN_REPAIR) {
                    throw new IllegalArgumentException("Inconsistent repair history");
                }
                List<WorkflowCursor> expected = new ArrayList<>();
                if (repair.decision() == WorkflowExecution.RepairDecision.REPAIR_DONE) {
                    for (int s = 0; s < state.outcomes().size(); s++) {
                        for (int r = 0; r < state.outcomes().get(s).size(); r++) {
                            expected.add(identity(new WorkflowExecution.Cursor(s, r)));
                        }
                    }
                } else if (repair.decision() == WorkflowExecution.RepairDecision.HOLD
                        && state.outcomes().get(state.cursor().section()).size() > state.cursor().rule()) {
                    expected.add(event.cursor());
                }
                if (repair.invalidation().rules().size() != expected.size()
                        || !new java.util.HashSet<>(repair.invalidation().rules()).equals(new java.util.HashSet<>(expected))) {
                    throw new IllegalArgumentException("Inconsistent repair invalidation");
                }
                state = WorkflowExecution.repairDecision(state, state.cursor(), repair.decision(), repair.justification(),
                        repair.outstandingDispositionEvidence());
                if (repair.outstandingDispositionEvidence() && state.status() != WorkflowExecution.Status.PENDING_EVIDENCE) {
                    throw new IllegalArgumentException("Evidence flag without disposition");
                }
            } else if (event instanceof TerminationEvent termination) {
                try {
                    state = WorkflowExecution.terminate(state, state.cursor(), termination.justification());
                } catch (IllegalStateException ex) {
                    throw new IllegalArgumentException("Inconsistent termination history", ex);
                }
            } else if (event instanceof EvidenceResolvedEvent resolved) {
                try {
                    state = WorkflowExecution.resolveEvidence(state, state.cursor(), resolved.disposition());
                } catch (IllegalStateException ex) {
                    throw new IllegalArgumentException("Inconsistent evidence resolution", ex);
                }
            }
        }
        if (!state.status().name().equals(lifecycle.name()) || !identity(state.cursor()).equals(cursor)) {
            throw new IllegalArgumentException("Inconsistent lifecycle or cursor");
        }
        return state;
    }
}