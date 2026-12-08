package nl.saxion.e6.recondition.domain;

import java.util.Arrays;

/**
 * Lifecycle status of a reconditioning job.
 */
public enum JobStatus {
    /** The operator can submit the current action, including checks, corrections and retests. */
    IN_PROGRESS(false),
    /** The job is blocked pending review by a technician or supervisor. */
    ESCALATED(true),
    /** The job is explicitly paused. */
    ON_HOLD(false),
    /** A technician has decided that the device will be repaired. */
    IN_REPAIR(false),
    /** Repair is complete; resuming restarts the workflow from the beginning. */
    REPAIRED(false),
    /** Completion or scrap was decided but required evidence remains outstanding. */
    PENDING_EVIDENCE(false),
    /** The workflow has advanced past its last step; undo can reopen the job. */
    COMPLETED(false),
    /** The job is marked scrapped; undo can reopen it. Physical disposal is external. */
    SCRAPPED(false),
    /** A person ended the job because the device cannot continue through this workflow. */
    TERMINATED(false),
    /** The job ended due to a recorded application error. */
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
