package nl.saxion.e6.reconditioner.workflow;

import io.temporal.activity.ActivityOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;

/**
 * Deterministic configuration-driven implementation of the Reconditioner workflow.
 */
public class ReconditionerWorkflowImpl implements ReconditionerWorkflow {

  private static final Logger logger = Workflow.getLogger(ReconditionerWorkflowImpl.class);

  private final ActivityOptions activityOptions =
      ActivityOptions.newBuilder()
          .setStartToCloseTimeout(Duration.ofSeconds(10))
          .build();

  private final ReconditionerActivities activities =
      Workflow.newActivityStub(ReconditionerActivities.class, activityOptions);

  private String jobId;
  private Long operatorId;
  private JobStatus status = JobStatus.INITIALIZING;
  private StepAction currentAction;
  private boolean isCompleted = false;

  private List<WorkflowSectionConfig> sections = new ArrayList<>();
  private int currentSectionIndex = 0;
  private int currentRuleIndex = 0;
  private boolean actionInFlight = false;
  private int totalStepsCompleted = 0;
  private String finalGrade = "A";

  private long nextActionRevision = 0;
  private final Map<Integer, Map<Integer, Map<Long, Map<String, Object>>>> stepAnswers =
      new HashMap<>();
  private boolean inCorrectiveActionLoop = false;
  private String stepNeedingRetest = null;

  //FIXME Status is not updated often enough
  private void updateJobStatus(JobStatus newStatus) {
    this.status = newStatus;
    Workflow.upsertTypedSearchAttributes(
            JobSearchAttributes.JOB_STATUS.valueSet(this.status.toString())
    );
  }

  @Override
  public ReconditionerWorkflowOutput run(ReconditionerWorkflowInput input) {
    // Note: The JobService has already initialized the job search attributes.
    long startTime = Workflow.currentTimeMillis();
    this.jobId = input.jobId();
    this.operatorId = input.operatorId();

    logger.info("Starting Reconditioner workflow for job: {}", jobId);

    if (input.configurationPayloadId() == null || input.configurationPayloadId() <= 0) {
      throw ApplicationFailure.newNonRetryableFailure(
          "Configuration payload ID must be positive", "MissingConfiguration");
    }

    activities.recordAuditTrail(
        jobId, "job-init", "JOB_STARTED", operatorId, "{\"deviceIdentifier\":\"" + input.deviceIdentifier() + "\"}");

    WorkflowConfig config =
        activities.loadConfigurationSnapshot(input.configurationPayloadId());

    if (config == null || config.sections() == null || config.sections().isEmpty()) {
      throw ApplicationFailure.newNonRetryableFailure(
          "No effective workflow configuration available", "MissingConfiguration");
    }
    this.sections = new ArrayList<>(config.sections());

    updateJobStatus(JobStatus.IN_PROGRESS);
    this.currentSectionIndex = 0;
    this.currentAction = buildStepActionForSection(this.sections.get(0));

    logger.info("Initial step prepared: {}", currentAction.stepKey());

    // Wait until the reconditioning process completes or terminates
    Workflow.await(() -> isCompleted);

    long endTime = Workflow.currentTimeMillis();
    logger.info("Reconditioner workflow completed with status: {}", status);

    return new ReconditionerWorkflowOutput(
        jobId,
        status.name(),
        status == JobStatus.COMPLETED ? finalGrade : null,
        startTime,
        endTime,
        totalStepsCompleted);
  }

  @Override
  public StepSubmissionResult submitStepActionIdempotently(StepSubmission submission) {
    try {
      return new StepSubmissionResult(submission, submitStepAction(submission), null, null);
    } catch (ApplicationFailure e) {
      if (!"ActionInProgress".equals(e.getType()) && !"InvalidStepSubmission".equals(e.getType())) {
        throw e;
      }
      return new StepSubmissionResult(submission, null, e.getType(), e.getOriginalMessage());
    }
  }

  @Override
  public StepAction submitStepAction(StepSubmission submission) {
    Workflow.await(() -> status != JobStatus.INITIALIZING && currentAction != null);
    if (actionInFlight) {
      throw ApplicationFailure.newNonRetryableFailure("Another action is in progress", "ActionInProgress");
    }
    try {
      validateStepAction(submission);
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw ApplicationFailure.newNonRetryableFailure(e.getMessage(), "InvalidStepSubmission");
    }
    actionInFlight = true;
    try {
    WorkflowSectionConfig currentSection = sections.get(currentSectionIndex);
    RuleEvaluationResult evalResult = inCorrectiveActionLoop
        ? RuleEvaluationResult.pass() : evaluateSectionRules(currentSection, submission.answers());
    if (evalResult.isHardSafetyViolation()) {
      status = JobStatus.AWAITING_SUPERVISOR;
      currentAction =
          new StepAction(
              jobId,
              "safety-escalation-review",
              "Safety Gate Lock",
              "Critical safety violation detected: " + evalResult.violationReason() + ". Awaiting supervisor resolution.",
              "ACTION_CONFIRM",
              true,
              false,
              Collections.emptyList(),
              status,
              null,
              ++nextActionRevision);
    }
    logger.info("Processing step submission for step: {}", submission.stepKey());

    // Persist operator answers in workflow state before yielding to activities
    if (submission.answers() != null) {
      stepAnswers.computeIfAbsent(currentSectionIndex, ignored -> new HashMap<>())
          .computeIfAbsent(inCorrectiveActionLoop ? -1 : currentRuleIndex, ignored -> new HashMap<>())
          .put(submission.actionRevision(), new HashMap<>(submission.answers()));
    }

    // Record uploaded media if present
    if (submission.assetReferences() != null) {
      for (String assetUri : submission.assetReferences()) {
        activities.storeMediaAssetReference(jobId, submission.stepKey(), assetUri, "image/jpeg");
      }
    }

    // Record step completion audit
    activities.recordAuditTrail(
        jobId,
        submission.stepKey(),
        "STEP_COMPLETED",
        submission.operatorId() != null ? submission.operatorId() : operatorId,
        "{ \"stepKey\": \"" + submission.stepKey() + "\" }");

    totalStepsCompleted++;

    // 1. If currently in corrective action loop
    if (inCorrectiveActionLoop) {
      if ("corrective-actions".equals(submission.stepKey())) {
        // Corrective action confirmed, move to retest
        inCorrectiveActionLoop = false;
        currentAction = buildRetestAction(stepNeedingRetest);
        return currentAction;
      }
    }

    // 2. Evaluate rules for current section
    if (evalResult.isHardSafetyViolation()) {
      logger.warn("Safety violation detected in step {}: {}", currentSection.sectionKey(), evalResult.violationReason());
      status = JobStatus.AWAITING_SUPERVISOR;
      activities.recordAuditTrail(
          jobId,
          currentSection.sectionKey(),
          "SAFETY_LOCK",
          operatorId,
          "{\"reason\":\"" + evalResult.violationReason() + "\"}");

      return currentAction;
    }

    if (evalResult.hasDefects()) {
      if (evalResult.isFixable() && !inCorrectiveActionLoop && stepNeedingRetest == null) {
        logger.info("Defect detected in step {}, routing to corrective action", currentSection.sectionKey());
        inCorrectiveActionLoop = true;
        stepNeedingRetest = currentSection.sectionKey();
        currentAction = buildCorrectiveAction(currentSection, evalResult.violationReason());
        return currentAction;
      } else {
        // Non-fixable or repeated failure -> Escalate
        logger.warn("Unresolved or non-fixable defect in step {}, escalating", currentSection.sectionKey());
        status = JobStatus.AWAITING_SUPERVISOR;
        activities.recordAuditTrail(
            jobId,
            currentSection.sectionKey(),
            "ESCALATED",
            operatorId,
            "{\"defect\":\"" + evalResult.violationReason() + "\"}");

        currentAction =
            new StepAction(
                jobId,
                "escalation-review",
                "Defect Escalation",
                "Unresolved defect detected: " + evalResult.violationReason() + ". Awaiting supervisor review.",
                "ACTION_CONFIRM",
                true,
                false,
                Collections.emptyList(),
                status,
                null,
                ++nextActionRevision);
        return currentAction;
      }
    }

    // Step passed successfully! Reset any retest tracker
    stepNeedingRetest = null;

    return advanceCursor();
    } finally {
      actionInFlight = false;
    }
  }

  private StepAction advanceCursor() {
    WorkflowSectionConfig section = sections.get(currentSectionIndex);
    if (section.rules() != null && ++currentRuleIndex < section.rules().size()) {
      currentAction = buildStepActionForSection(section);
      return currentAction;
    }
    currentRuleIndex = 0;
    currentSectionIndex++;
    if (currentSectionIndex < sections.size()) {
      currentAction = buildStepActionForSection(sections.get(currentSectionIndex));
      return currentAction;
    } else {
      // Reconditioning completed successfully
      status = JobStatus.COMPLETED;
      activities.recordAuditTrail(
          jobId, "job-completed", "JOB_COMPLETED", operatorId, "{\"finalGrade\":\"" + finalGrade + "\"}");

      currentAction =
          new StepAction(
              jobId,
              "job-completed",
              "Reconditioning Completed",
              "All reconditioning and inspection steps successfully completed.",
              "COMPLETED",
              false,
              false,
              Collections.emptyList(),
              status,
              "Device successfully reconditioned with final grade: " + finalGrade,
              ++nextActionRevision);

      isCompleted = true;
      return currentAction;
    }
  }

  @Override
  public void validateStepAction(StepSubmission submission) {
    if (submission == null) {
      throw new IllegalArgumentException("Step submission must not be null");
    }
    if (status != JobStatus.IN_PROGRESS || currentAction == null) {
      throw new IllegalStateException("Cannot submit action when job status is: " + status);
    }
    if (!currentAction.stepKey().equals(submission.stepKey())) {
      throw new IllegalArgumentException("Submission does not match the current step");
    }
    if (submission.actionRevision() == null
        || submission.actionRevision().longValue() != currentAction.actionRevision()) {
      throw new IllegalArgumentException("Submission does not match the current action revision");
    }
    List<StepRulePrompt> prompts = currentAction.rules();
    Map<String, Object> answers = submission.answers();
    if (prompts != null && !prompts.isEmpty()) {
      String ruleKey = prompts.get(0).ruleKey();
      if (answers == null || answers.size() != 1 || !answers.containsKey(ruleKey)
          || answers.get(ruleKey) == null) {
        throw new IllegalArgumentException("Submission must contain only the current rule answer: " + ruleKey);
      }
      if (!inCorrectiveActionLoop) {
        WorkflowRuleConfig rule = sections.get(currentSectionIndex).rules().get(currentRuleIndex);
        validateRuleAnswer(rule, answers.get(ruleKey));
        if (currentAction.photoRequired()) {
          throw new IllegalStateException("Rule evidence cannot be stored durably yet: " + ruleKey);
        }
      } else if (!isAffirmative(answers.get(ruleKey))) {
        throw new IllegalArgumentException("Corrective action must be confirmed");
      }
    } else if (answers != null && !answers.isEmpty()) {
      throw new IllegalArgumentException("Section-only actions do not accept rule answers");
    }
    if (currentAction.photoRequired()
        && (submission.assetReferences() == null || submission.assetReferences().isEmpty())) {
      throw new IllegalArgumentException(
          "Photo evidence is mandatory for step: " + submission.stepKey());
    }
  }

  @Override
  public void resolveEscalation(EscalationResolution resolution) {
    Workflow.await(() -> !actionInFlight);
    logger.info("Supervisor resolving escalation with decision: {}", resolution.decision());

    if (status != JobStatus.AWAITING_SUPERVISOR) {
      logger.warn("Escalation resolution received but job is not in AWAITING_SUPERVISOR status");
      return;
    }

    actionInFlight = true;
    try {
    activities.recordAuditTrail(
        jobId,
        currentAction != null ? currentAction.stepKey() : "escalation",
        "ESCALATION_RESOLVED",
        resolution.supervisorId(),
        "{\"decision\":\"" + resolution.decision() + "\",\"justification\":\"" + resolution.justificationText() + "\"}");

    switch (resolution.decision()) {
      case "UNLOCK_AND_PROCEED" -> {
        status = JobStatus.IN_PROGRESS;
        stepNeedingRetest = null;
        inCorrectiveActionLoop = false;
        advanceCursor();
      }
      case "RETRY_STEP" -> {
        status = JobStatus.IN_PROGRESS;
        inCorrectiveActionLoop = false;
        stepNeedingRetest = null;
        currentAction = buildStepActionForSection(sections.get(currentSectionIndex));
      }
      case "SCRAP_DEVICE" -> {
        status = JobStatus.SCRAPPED;
        isCompleted = true;
        currentAction =
            new StepAction(
                jobId,
                "device-scrapped",
                "Device Scrapped",
                "Device marked as scrapped by supervisor: " + resolution.justificationText(),
                "TERMINATED",
                false,
                false,
                Collections.emptyList(),
                status,
                "Device scrapped.",
                ++nextActionRevision);
      }
      default -> logger.error("Unknown escalation decision: {}", resolution.decision());
    }
    } finally {
      actionInFlight = false;
    }
  }

  @Override
  public StepAction getCurrentAction() {
    if (currentAction != null) {
      return currentAction;
    }
    return null;
  }

  @Override
  public JobStatus getJobStatus() {
    return status;
  }

  // --- Helper Methods ---

  private void validateRuleAnswer(WorkflowRuleConfig rule, Object answer) {
    String type = rule.ruleType();
    if (!"SAFETY_GATE".equalsIgnoreCase(type)
        && !"INSPECTION_POINT".equalsIgnoreCase(type)
        && !"APPROVED_ACTION".equalsIgnoreCase(type)) {
      throw new IllegalStateException("Unsupported rule type: " + type);
    }
    if (!isAffirmative(answer) && !isNegative(answer)) {
      throw new IllegalArgumentException("Unsupported answer for rule: " + rule.ruleKey());
    }
    if ("APPROVED_ACTION".equalsIgnoreCase(type) && !isAffirmative(answer)) {
      throw new IllegalArgumentException("Approved action must be confirmed: " + rule.ruleKey());
    }
    if ("SAFETY_GATE".equalsIgnoreCase(type) && isAffirmative(answer)) {
      Object action = rule.metadata() == null ? null : rule.metadata().get("risk_action");
      if (!(action instanceof String) || !"LOCK_JOB".equalsIgnoreCase((String) action)) {
        throw new IllegalStateException("Unsupported safety risk action for rule: " + rule.ruleKey());
      }
    }
  }

  private boolean isAffirmative(Object answer) {
    return Boolean.TRUE.equals(answer)
        || "YES".equalsIgnoreCase(String.valueOf(answer))
        || "TRUE".equalsIgnoreCase(String.valueOf(answer));
  }

  private boolean isNegative(Object answer) {
    return Boolean.FALSE.equals(answer)
        || "NO".equalsIgnoreCase(String.valueOf(answer))
        || "FALSE".equalsIgnoreCase(String.valueOf(answer));
  }

  private StepAction buildStepActionForSection(WorkflowSectionConfig section) {
    List<StepRulePrompt> rulePrompts = new ArrayList<>();
    boolean photoRequired = false;

    if (section.rules() != null && !section.rules().isEmpty()) {
      WorkflowRuleConfig rule = section.rules().get(currentRuleIndex);
        rulePrompts.add(
            new StepRulePrompt(
                rule.ruleKey(),
                rule.ruleType(),
                rule.displayName(),
                rule.description(),
                rule.metadata()));

        if (rule.metadata() != null
            && Boolean.TRUE.equals(rule.metadata().get("photo_required"))) {
          photoRequired = true;
        }
    }

    String stepType = determineStepType(section);
    if ("PHOTO".equalsIgnoreCase(stepType) || section.sectionKey().contains("photo") || section.sectionKey().contains("evidence")) {
      photoRequired = true;
    }

    String instruction = section.displayName() + " - Please follow instructions and record observations.";

    return new StepAction(
        jobId,
        section.sectionKey(),
        section.displayName(),
        instruction,
        stepType,
        section.required(),
        photoRequired,
        rulePrompts,
        status,
        null,
        ++nextActionRevision);
  }

  private StepAction buildCorrectiveAction(WorkflowSectionConfig failedSection, String defect) {
    List<StepRulePrompt> prompts = new ArrayList<>();
    prompts.add(
        new StepRulePrompt(
            "corrective-fix-confirm",
            "APPROVED_ACTION",
            "Confirm Corrective Action Applied",
            "Perform approved fix for: " + defect + ", then confirm to proceed to retest.",
            Collections.emptyMap()));

    return new StepAction(
        jobId,
        "corrective-actions",
        "Corrective Action: " + failedSection.displayName(),
        "Apply recommended repair for " + defect + " before retesting.",
        "ACTION_CONFIRM",
        true,
        false,
        prompts,
        status,
        null,
        ++nextActionRevision);
  }

  private StepAction buildRetestAction(String failedStepKey) {
    WorkflowSectionConfig section =
        sections.stream()
            .filter(s -> s.sectionKey().equals(failedStepKey))
            .findFirst()
            .orElse(sections.get(currentSectionIndex));

    StepAction baseAction = buildStepActionForSection(section);
    return new StepAction(
        jobId,
        baseAction.stepKey(),
        "Retest: " + baseAction.displayName(),
        "Repeat verification after corrective action.",
        baseAction.stepType(),
        baseAction.required(),
        baseAction.photoRequired(),
        baseAction.rules(),
        status,
        null,
        baseAction.actionRevision());
  }

  private String determineStepType(WorkflowSectionConfig section) {
    String ruleType = section.ruleType();
    if ("PHOTO".equalsIgnoreCase(ruleType) || section.sectionKey().contains("evidence")) {
      return "PHOTO";
    } else if ("SAFETY_GATE".equalsIgnoreCase(ruleType) || "QUESTION_YES_NO".equalsIgnoreCase(ruleType)) {
      return "QUESTION_YES_NO";
    } else if ("CHECKLIST".equalsIgnoreCase(ruleType) || "INSPECTION_POINT".equalsIgnoreCase(ruleType)) {
      return "CHECKLIST";
    } else if ("MULTI_CHOICE".equalsIgnoreCase(ruleType)) {
      return "MULTI_CHOICE";
    }
    return "CHECKLIST";
  }

  private RuleEvaluationResult evaluateSectionRules(
      WorkflowSectionConfig section, Map<String, Object> answers) {
    if (answers == null || answers.isEmpty() || section.rules() == null) {
      return RuleEvaluationResult.pass();
    }

    for (WorkflowRuleConfig rule : List.of(section.rules().get(currentRuleIndex))) {
      Object answer = answers.get(rule.ruleKey());
      if (answer == null) {
        continue;
      }

      boolean isSafetyGate = "SAFETY_GATE".equalsIgnoreCase(rule.ruleType());

      if (isSafetyGate) {
        // For safety gate, TRUE / HAZARD / FAIL indicates a critical safety hazard
        if (isAffirmative(answer)) {
          return RuleEvaluationResult.hardSafetyViolation(
              rule.displayName() + " failed: " + answer);
        }
      } else if ("INSPECTION_POINT".equalsIgnoreCase(rule.ruleType())) {
        // For standard inspection / test, FALSE / FAIL / DEFECT indicates a defect
        if (isNegative(answer)) {
          boolean fixable = true;
          if (rule.metadata() != null && rule.metadata().containsKey("fixable")) {
            fixable =
                Boolean.TRUE.equals(rule.metadata().get("fixable"))
                    || "true".equalsIgnoreCase(String.valueOf(rule.metadata().get("fixable")));
          }
          return RuleEvaluationResult.defect(rule.displayName() + " defect identified", fixable);
        }
      }
    }

    return RuleEvaluationResult.pass();
  }


  private static class RuleEvaluationResult {
    private final boolean pass;
    private final boolean hardSafetyViolation;
    private final boolean defect;
    private final boolean fixable;
    private final String violationReason;

    private RuleEvaluationResult(
        boolean pass,
        boolean hardSafetyViolation,
        boolean defect,
        boolean fixable,
        String violationReason) {
      this.pass = pass;
      this.hardSafetyViolation = hardSafetyViolation;
      this.defect = defect;
      this.fixable = fixable;
      this.violationReason = violationReason;
    }

    public static RuleEvaluationResult pass() {
      return new RuleEvaluationResult(true, false, false, false, null);
    }

    public static RuleEvaluationResult hardSafetyViolation(String reason) {
      return new RuleEvaluationResult(false, true, false, false, reason);
    }

    public static RuleEvaluationResult defect(String reason, boolean fixable) {
      return new RuleEvaluationResult(false, false, true, fixable, reason);
    }

    public boolean isHardSafetyViolation() {
      return hardSafetyViolation;
    }

    public boolean hasDefects() {
      return defect;
    }

    public boolean isFixable() {
      return fixable;
    }

    public String violationReason() {
      return violationReason;
    }
  }
}
