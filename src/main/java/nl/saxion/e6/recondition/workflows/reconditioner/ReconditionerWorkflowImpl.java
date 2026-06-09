package nl.saxion.e6.recondition.workflows.reconditioner;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import org.slf4j.Logger;

/**
 * Implementation of the HTTP workflow.
 *
 * <p>This workflow demonstrates a simple pattern of calling an activity to perform an HTTP GET
 * request.
 */
public class ReconditionerWorkflowImpl implements ReconditionerWorkflow {

  private static final Logger logger = Workflow.getLogger(ReconditionerWorkflowImpl.class);

  /** Activity options with a 3-second timeout (matching Python implementation). */
  private final ActivityOptions activityOptions =
      ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(3)).build();

  /** Activity stub for executing HTTP activities. */
  private final ReconditionerActivities activities =
      Workflow.newActivityStub(ReconditionerActivities.class, activityOptions);

  //  private Answers answers;
  //  private InspectionResult inspection;
  //  private TestResult testResult;

  private boolean waiting = true;

  // ---- SIGNAL HANDLERS ----

  //  @Override
  //  public void submitAnswers(Answers answers) {
  //    this.answers = answers;
  //    this.waiting = false;
  //  }
  //
  //  @Override
  //  public void submitInspection(InspectionResult result) {
  //    this.inspection = result;
  //    this.waiting = false;
  //  }
  //
  //  @Override
  //  public void submitTestResult(TestResult result) {
  //    this.testResult = result;
  //    this.waiting = false;
  //  }

  private void waitForInput() {
    waiting = true;
    Workflow.await(() -> !waiting);
  }

  // ---- MAIN WORKFLOW ----

  @Override
  public ReconditionerWorkflowOutput run(ReconditionerWorkflowInput input) {
    logger.info("Starting Reconditioner workflow for URL: {}", input.url());

    // Execute the HTTP GET activity
    ReconditionerGetActivityInput activityInput = new ReconditionerGetActivityInput(input.url());
    ReconditionerGetActivityOutput activityOutput = activities.httpGet(activityInput);

    // Load configuration (activity in real system)
    //    DeviceConfig config = loadConfig(input);

    // -------------------------
    // STEP 1: SAFETY GATE
    // -------------------------

    //    try {
    //      runSafetyGate(config);
    //    } catch (SafetyException e) {
    //      return escalate("Safety failure");
    //    }

    // -------------------------
    // STEP 2: INSPECTION
    // -------------------------
    //    presentStep("INSPECTION", config);

    waitForInput();

    // -------------------------
    // STEP 3: FUNCTIONAL TEST
    // -------------------------
    //    presentStep("FUNCTION_TEST", config);

    waitForInput();

    //    TestResult initialTest = this.testResult;

    // -------------------------
    // STEP 4: PERFORMANCE CHECK
    // -------------------------
    //    presentStep("PERFORMANCE_TEST", config);

    waitForInput();

    //    TestResult performance = this.testResult;

    // -------------------------
    // STEP 5: RULE EVALUATION
    // -------------------------
    //    Decision decision = evaluateRules(answers, inspection, initialTest, performance, config);
    //
    //    if (decision.requiresEscalation) {
    //      return escalate("Escalation triggered by rules");
    //    }

    // -------------------------
    // STEP 6: CORRECTIVE ACTIONS
    // -------------------------
    //    if (decision.requiresCorrection) {
    //
    //      presentStep("CORRECTIVE_ACTIONS", config);
    //
    //      waitForInput(); // confirmation
    //
    //      // -------------------------
    //      // RE-TEST
    //      // -------------------------
    //      presentStep("RETEST", config);
    //
    //      waitForInput();
    //
    //      if (!testResult.result.equals("NORMAL")) {
    //        return escalate("Failed after correction");
    //      }
    return null;
  }

  // -------------------------
  // STEP 7: CLASSIFICATION
  // -------------------------
  //    ClassificationResult classification = classify(decision, config);
  //
  //    if (classification.escalate) {
  //      return escalate("Classification escalation");
  //    }

  // -------------------------
  // STEP 8: FINISH
  // -------------------------

  //    logger.info(
  //            "Reconditioner workflow completed. Status code: {}, Response length: {}",
  //            activityOutput.statusCode(),
  //            activityOutput.responseText().length());
  //
  //    // Return the workflow output
  //    return new ReconditionerWorkflowOutput(
  //            activityOutput.responseText(), input.url(), activityOutput.statusCode());
  //    completeJob(classification);

  //    return new JobResult("DONE", classification.grade);
  //  }

  // ---- HELPER METHODS ----

  //  private DeviceConfig loadConfig(JobInput input) {
  //    // Normally Activity call → Config service
  //    return new DeviceConfig();
  //  }
  //
  //  private void runSafetyGate(DeviceConfig config) {
  //
  //    for (SafetyQuestion q : config.getSafetyQuestions()) {
  //
  //      presentQuestion(q);
  //
  //      waitForAnswers();
  //
  //      if (isUnsafeAnswer(q, answers)) {
  //        lockJob("Safety issue detected: " + q.getId());
  //        throw new SafetyException();
  //      }
  //    }
  //  }
  //
  //  private void presentStep(String step, DeviceConfig config) {
  //    // store step in state store / projection
  //  }
  //
  //  private boolean isSafetyFailure(Answers answers, DeviceConfig config) {
  //    return answers.values.values().stream().anyMatch(v -> v);
  //  }
  //
  //  private Decision evaluateRules(
  //      Answers answers,
  //      InspectionResult inspection,
  //      TestResult functional,
  //      TestResult performance,
  //      DeviceConfig config) {
  //
  //    // Call custom rule engine here
  //    return new Decision(false, false);
  //  }
  //
  //  private ClassificationResult classify(Decision decision, DeviceConfig config) {
  //    return new ClassificationResult("A", false);
  //  }
  //
  //  private JobResult escalate(String reason) {
  //    // record escalation + lock
  //    return new JobResult("ESCALATED", reason);
  //  }
  //
  //  private void lockJob(String reason) {
  //    // persist lock state
  //  }
  //
  //  private void completeJob(ClassificationResult classification) {
  //    // persist final state
  //  }
}
