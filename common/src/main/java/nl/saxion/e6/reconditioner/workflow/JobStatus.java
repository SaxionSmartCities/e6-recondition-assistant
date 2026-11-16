package nl.saxion.e6.reconditioner.workflow;

/**
 * Lifecycle status of a reconditioning job.
 */
public enum JobStatus {
    INTAKE,
    IN_PROGRESS,
    SAFETY_GATE,
    ESCALATED,
    TECH_REVIEW,
    COMPLETED,
    SCRAPPED,
    INITIALIZING,
    AWAITING_SUPERVISOR,
    FAILED,
}
