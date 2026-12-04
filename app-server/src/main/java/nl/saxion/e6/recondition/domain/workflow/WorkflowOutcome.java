package nl.saxion.e6.recondition.domain.workflow;

import java.util.Objects;

/**
 * An answer associated with a specific rule occurrence.
 */
public record WorkflowOutcome(WorkflowCursor cursor, Answer answer) {
    public WorkflowOutcome {
        Objects.requireNonNull(cursor, "cursor");
        Objects.requireNonNull(answer, "answer");
    }

    public enum Answer {PASS, FAIL}
}