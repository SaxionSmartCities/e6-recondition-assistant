package nl.saxion.e6.reconditioner.workflow;

import java.util.Arrays;

/**
 * Lifecycle status of a reconditioning job.
 */
public enum JobStatus {
    INTAKE(false),
    IN_PROGRESS(false),
    SAFETY_GATE(true),
    ESCALATED(true),
    TECH_REVIEW(true),
    COMPLETED(false),
    SCRAPPED(false),
    INITIALIZING(false),
    AWAITING_SUPERVISOR(true),
    FAILED(false);

    private final boolean escalated;

    JobStatus(boolean escalated) {
        this.escalated = escalated;
    }

    public boolean isEscalated() {
        return escalated;
    }

    public static JobStatus[] getEscalatedValues() {
        return Arrays.stream(values()).filter(JobStatus::isEscalated).toArray(JobStatus[]::new);
    }
}
