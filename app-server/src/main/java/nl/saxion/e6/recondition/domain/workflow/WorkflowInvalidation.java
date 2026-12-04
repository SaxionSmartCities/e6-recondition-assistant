package nl.saxion.e6.recondition.domain.workflow;

import java.util.List;

/**
 * The exact rule identities invalidated by an ordered history event.
 */
public record WorkflowInvalidation(List<WorkflowCursor> rules) {
    public WorkflowInvalidation {
        rules = List.copyOf(rules);
        if (rules.size() != new java.util.HashSet<>(rules).size()) {
            throw new IllegalArgumentException("Duplicate invalidated rule identity");
        }
    }
}