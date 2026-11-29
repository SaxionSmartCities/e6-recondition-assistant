package nl.saxion.e6.reconditioner.workflow;

/**
 * Lifecycle status of a reconditioning job.
 */
public enum JobStatus {
  INITIALIZING,
  IN_PROGRESS,
  AWAITING_SUPERVISOR,
  COMPLETED,
  FAILED,
  SCRAPPED
}
