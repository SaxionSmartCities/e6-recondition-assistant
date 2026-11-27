package nl.saxion.e6.reconditioner.workflow;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Workflow interface for the Guided Reconditioning Assistant.
 *
 * <p>Orchestrates the sequence of reconditioning sections, dynamically driven by the effective
 * configuration of the device type. Provides synchronous steering via Temporal Updates,
 * queries for status, and supervisor intervention via Signals.
 */
@WorkflowInterface
public interface ReconditionerWorkflow {

  /**
   * Executes the reconditioning workflow for an electrical device.
   *
   * @param input Input containing job ID, device type, device identifier, and operator context
   * @return The final workflow output summary upon completion
   */
  @WorkflowMethod
  ReconditionerWorkflowOutput run(ReconditionerWorkflowInput input);

  /**
   * Synchronously submits an operator step action, evaluates rules, advances workflow state,
   * and returns the next step action.
   *
   * @param submission Operator answers, observations, and media references for the current step
   * @return The next action for the operator to perform
   */
  @UpdateMethod
  StepAction submitStepAction(StepSubmission submission);

  /** Submits an action and returns its payload with the result for idempotent callers. */
  @UpdateMethod
  StepSubmissionResult submitStepActionIdempotently(StepSubmission submission);

  /**
   * Validates the step submission prior to applying the update.
   *
   * @param submission Step submission data
   */
  @UpdateValidatorMethod(updateName = "submitStepAction")
  void validateStepAction(StepSubmission submission);

  /**
   * Signal sent by a supervisor to resolve an escalated or safety-locked job.
   *
   * @param resolution Supervisor override decision and mandatory justification
   */
  @SignalMethod
  void resolveEscalation(EscalationResolution resolution);

  /**
   * Queries the current active step action without mutating workflow state.
   *
   * @return Current step action
   */
  @QueryMethod
  StepAction getCurrentAction();

  /**
   * Queries the current job lifecycle status.
   *
   * @return Current job status
   */
  @QueryMethod
  JobStatus getJobStatus();

  /** Returns a single snapshot of the workflow's current status and progress. */
  @QueryMethod
  JobStatusInfo getStatusInfo();
}
