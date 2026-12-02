package nl.saxion.e6.recondition.domain.workflow;

import nl.saxion.e6.recondition.domain.JobStatus;

/**
 * Summary of current job status.
 *
 * @param jobId Unique identifier of the job
 * @param status Overall job lifecycle status
 * @param currentStepKey Current active step key
 * @param totalStepsCompleted Successfully passed configured actions; older executions may count submissions
 * @param finalGrade Final classification grade if completed
 */
public record JobStatusInfo(
    String jobId,
    JobStatus status,
    String currentStepKey,
    int totalStepsCompleted,
    String finalGrade,
    String currentSectionKey,
    String currentSection) {
  public JobStatusInfo(String jobId, JobStatus status, String currentStepKey,
      int totalStepsCompleted, String finalGrade) {
    this(jobId, status, currentStepKey, totalStepsCompleted, finalGrade, null, null);
  }
}
