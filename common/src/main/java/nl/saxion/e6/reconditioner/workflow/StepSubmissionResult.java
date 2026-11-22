package nl.saxion.e6.reconditioner.workflow;

/** Durable update result, including the submission associated with the update ID. */
public record StepSubmissionResult(
    StepSubmission submission, StepAction action, String errorType, String errorMessage) {}