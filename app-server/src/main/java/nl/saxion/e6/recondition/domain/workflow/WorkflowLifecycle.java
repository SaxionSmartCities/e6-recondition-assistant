package nl.saxion.e6.recondition.domain.workflow;

/**
 * Lifecycle of the independent workflow model, not the existing persistence status.
 */
public enum WorkflowLifecycle {
    IN_PROGRESS, ESCALATED, ON_HOLD, IN_REPAIR, REPAIRED, PENDING_EVIDENCE,
    COMPLETED, SCRAPPED, TERMINATED, FAILED;

    public boolean isTerminal() {
        return this == COMPLETED || this == SCRAPPED || this == TERMINATED || this == FAILED;
    }
}