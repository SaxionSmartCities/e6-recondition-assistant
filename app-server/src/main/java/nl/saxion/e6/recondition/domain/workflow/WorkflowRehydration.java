package nl.saxion.e6.recondition.domain.workflow;

import java.util.List;
import java.util.Objects;

/** Identity-aware adapter for the evidence-free, linear execution path. */
public final class WorkflowRehydration {
    private final WorkflowSnapshot snapshot;
    private final List<WorkflowExecution.Section> sections;

    public WorkflowRehydration(WorkflowSnapshot snapshot) {
        this.snapshot = Objects.requireNonNull(snapshot);
        this.sections = snapshot.sections().stream().map(section -> new WorkflowExecution.Section(
                section.rules().stream().map(rule -> new WorkflowExecution.Rule(
                        WorkflowExecution.RuleType.valueOf(rule.type().name()), rule.weight(),
                        rule.safetyPriority() == null ? null
                                : WorkflowExecution.Priority.valueOf(rule.safetyPriority().name()))).toList(),
                section.scrapCutoff(), section.escalationCutoff(), section.scrapOnAllScoredRulesFail())).toList();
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

    /**
     * Replays answers in execution order. Callers must reject non-answer history events before invoking this method;
     * invalidations, evidence, and lifecycle commands are not supported by this linear slice.
     */
    public WorkflowExecution.State rehydrate(List<WorkflowOutcome> outcomes, List<WorkflowInvalidation> invalidations,
                                              WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
        Objects.requireNonNull(lifecycle);
        Objects.requireNonNull(cursor);
        if (List.copyOf(invalidations).stream().anyMatch(invalidation -> !invalidation.rules().isEmpty())) {
            throw new IllegalArgumentException("Invalidations are not supported");
        }
        if (lifecycle != WorkflowLifecycle.IN_PROGRESS && lifecycle != WorkflowLifecycle.ESCALATED
                && lifecycle != WorkflowLifecycle.COMPLETED && lifecycle != WorkflowLifecycle.SCRAPPED) {
            throw new IllegalArgumentException("Unsupported lifecycle");
        }
        var state = start();
        for (var outcome : List.copyOf(outcomes)) {
            if (state.status() != WorkflowExecution.Status.IN_PROGRESS
                    || !identity(state.cursor()).equals(outcome.cursor())) {
                throw new IllegalArgumentException("Inconsistent outcome history");
            }
            state = WorkflowExecution.answer(state, state.cursor(),
                    WorkflowExecution.Outcome.valueOf(outcome.answer().name()), false);
        }
        if (!state.status().name().equals(lifecycle.name()) || !identity(state.cursor()).equals(cursor)) {
            throw new IllegalArgumentException("Inconsistent lifecycle or cursor");
        }
        return state;
    }
}