package nl.saxion.e6.reconditioner.workflow;

/**
 * Output data produced when a Reconditioner workflow completes or terminates.
 *
 * @param jobId Unique identifier of the job
 * @param finalStatus Final status of the job (COMPLETED, SCRAPPED, FAILED)
 * @param finalGrade Assigned classification grade or null if failed/scrapped
 * @param startTimeMillis Start timestamp in epoch milliseconds
 * @param endTimeMillis End timestamp in epoch milliseconds
 * @param totalStepsCompleted Number of steps successfully processed
 */
public record ReconditionerWorkflowOutput(
    String jobId,
    String finalStatus,
    String finalGrade,
    long startTimeMillis,
    long endTimeMillis,
    int totalStepsCompleted) {}
