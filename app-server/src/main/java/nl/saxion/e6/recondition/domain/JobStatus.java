package nl.saxion.e6.recondition.domain;

import java.util.Arrays;

/**
 * Lifecycle status of a reconditioning job.
 */
public enum JobStatus {
    IN_PROGRESS(false),
    ESCALATED(true),
    SAFETY_STOP(true),
    ON_HOLD(false),
    COMPLETED(false),
    SCRAPPED(false),
    REJECTED(false),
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
