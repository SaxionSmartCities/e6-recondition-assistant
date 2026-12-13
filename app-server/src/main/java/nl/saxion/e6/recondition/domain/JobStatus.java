package nl.saxion.e6.recondition.domain;

/**
 * Lifecycle status of a reconditioning job.
 */
public enum JobStatus {
    /** The operator can submit the current action, including checks, corrections and retests. */
    IN_PROGRESS,
    /** The job is blocked pending review by a technician or supervisor. */
    ESCALATED,
    /** The job is explicitly paused. */
    ON_HOLD,
    /** A technician has decided that the device will be repaired. */
    IN_REPAIR,
    /** Repair is complete; resuming restarts the workflow from the beginning. */
    REPAIRED,
    /** Completion or scrap was decided but required evidence remains outstanding. */
    PENDING_EVIDENCE,
    /** The workflow has advanced past its last step; undo can reopen the job. */
    COMPLETED,
    /** The job is marked scrapped; undo can reopen it. Physical disposal is external. */
    SCRAPPED,
    /** A person ended the job because the device cannot continue through this workflow. */
    TERMINATED,
    /** The job ended due to a recorded application error. */
    FAILED;

    public boolean isTerminal() {
        return this == COMPLETED || this == SCRAPPED || this == TERMINATED || this == FAILED;
    }

}
