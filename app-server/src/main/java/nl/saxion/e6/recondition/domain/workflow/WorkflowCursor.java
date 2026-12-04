package nl.saxion.e6.recondition.domain.workflow;

/**
 * Identifies a rule within a particular section occurrence.
 */
public record WorkflowCursor(String occurrenceId, String ruleId) {
    public WorkflowCursor {
        if (occurrenceId == null || occurrenceId.isBlank() || ruleId == null || ruleId.isBlank()) {
            throw new IllegalArgumentException("Cursor requires occurrence and rule identities");
        }
    }
}