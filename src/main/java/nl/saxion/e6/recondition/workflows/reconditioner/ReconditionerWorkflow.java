package nl.saxion.e6.recondition.workflows.reconditioner;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Workflow interface for the Reconditioner Assistant.
 *
 * <p>This workflow orchestrates an inspection request through activities.
 */
@WorkflowInterface
public interface ReconditionerWorkflow {

  /**
   * Executes the reconditioning workflow to inspect and recondition an electrical device.
   *
   * @param input The workflow input containing the URL to fetch
   * @return The workflow output containing the response text, URL, and status code
   */
  @WorkflowMethod
  ReconditionerWorkflowOutput run(ReconditionerWorkflowInput input);

//  @SignalMethod
//  void submitAnswers(Answers answers);
//
//  @SignalMethod
//  void submitInspection(InspectionResult result);
//
//  @SignalMethod
//  void submitTestResult(TestResult result);
}
