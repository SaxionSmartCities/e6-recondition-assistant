package nl.saxion.e6.reconditioner.workflow;

import io.temporal.activity.ActivityOptions;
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
  private int totalStepsCompleted = 0;
  private String finalGrade = "A";

  private final Map<String, Map<String, Object>> stepAnswers = new HashMap<>();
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

    activities.recordAuditTrail(
        jobId, "job-init", "JOB_STARTED", operatorId, "{\"deviceIdentifier\":\"" + input.deviceIdentifier() + "\"}");

    WorkflowConfig config =
        activities.loadEffectiveConfiguration(input.deviceTypeId(), input.organizationId());

    if (config != null && config.sections() != null && !config.sections().isEmpty()) {
      this.sections = new ArrayList<>(config.sections());
    } else {
      this.sections = createDefaultSections();
    }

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
  public StepAction submitStepAction(StepSubmission submission) {
    Workflow.await(() -> status != JobStatus.INITIALIZING && currentAction != null);
    logger.info("Processing step submission for step: {}", submission.stepKey());

    // Record uploaded media if present
    if (submission.assetReferences() != null) {
      for (String assetUri : submission.assetReferences()) {
        activities.storeMediaAssetReference(jobId, submission.stepKey(), assetUri, "image/jpeg");
      }
    }

    // Persist operator answers
    if (submission.answers() != null) {
      stepAnswers.put(submission.stepKey(), new HashMap<>(submission.answers()));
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
    WorkflowSectionConfig currentSection = sections.get(currentSectionIndex);
    RuleEvaluationResult evalResult = evaluateSectionRules(currentSection, submission.answers());

    if (evalResult.isHardSafetyViolation()) {
      logger.warn("Safety violation detected in step {}: {}", currentSection.sectionKey(), evalResult.violationReason());
      status = JobStatus.AWAITING_SUPERVISOR;
      activities.recordAuditTrail(
          jobId,
          currentSection.sectionKey(),
          "SAFETY_LOCK",
          operatorId,
          "{\"reason\":\"" + evalResult.violationReason() + "\"}");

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
              null);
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
                null);
        return currentAction;
      }
    }

    // Step passed successfully! Reset any retest tracker
    stepNeedingRetest = null;

    // Advance to next section
    currentSectionIndex++;
    if (currentSectionIndex < sections.size()) {
      WorkflowSectionConfig nextSection = sections.get(currentSectionIndex);
      currentAction = buildStepActionForSection(nextSection);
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
              "Device successfully reconditioned with final grade: " + finalGrade);

      isCompleted = true;
      return currentAction;
    }
  }

  @Override
  public void validateStepAction(StepSubmission submission) {
    if (submission == null) {
      throw new IllegalArgumentException("Step submission must not be null");
    }
    if (status == JobStatus.COMPLETED || status == JobStatus.SCRAPPED || status == JobStatus.FAILED) {
      throw new IllegalStateException("Cannot submit action when job is in terminal status: " + status);
    }
    boolean photoReq = (currentAction != null && currentAction.photoRequired())
        || (submission.stepKey() != null
            && (submission.stepKey().contains("evidence") || submission.stepKey().contains("photo")));
    if (photoReq
        && (submission.assetReferences() == null || submission.assetReferences().isEmpty())) {
      throw new IllegalArgumentException(
          "Photo evidence is mandatory for step: " + submission.stepKey());
    }
  }

  @Override
  public void resolveEscalation(EscalationResolution resolution) {
    logger.info("Supervisor resolving escalation with decision: {}", resolution.decision());

    if (status != JobStatus.AWAITING_SUPERVISOR) {
      logger.warn("Escalation resolution received but job is not in AWAITING_SUPERVISOR status");
      return;
    }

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
        currentSectionIndex++;
        if (currentSectionIndex < sections.size()) {
          currentAction = buildStepActionForSection(sections.get(currentSectionIndex));
        } else {
          status = JobStatus.COMPLETED;
          isCompleted = true;
          currentAction =
              new StepAction(
                  jobId,
                  "job-completed",
                  "Reconditioning Completed",
                  "Supervisor approved completion.",
                  "COMPLETED",
                  false,
                  false,
                  Collections.emptyList(),
                  status,
                  "Device passed supervisor override.");
        }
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
                "Device scrapped.");
      }
      default -> logger.error("Unknown escalation decision: {}", resolution.decision());
    }
  }

  @Override
  public StepAction getCurrentAction() {
    if (currentAction != null) {
      return currentAction;
    }
    return new StepAction(
        jobId != null ? jobId : "",
        "initial-evidence",
        "Initial Evidence Photo",
        "Capture initial condition photo",
        "PHOTO",
        true,
        true,
        Collections.emptyList(),
        status,
        null);
  }

  @Override
  public JobStatus getJobStatus() {
    return status;
  }

  // --- Helper Methods ---

  private StepAction buildStepActionForSection(WorkflowSectionConfig section) {
    List<StepRulePrompt> rulePrompts = new ArrayList<>();
    boolean photoRequired = false;

    if (section.rules() != null) {
      for (WorkflowRuleConfig rule : section.rules()) {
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
        null);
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
        null);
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
        null);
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

    for (WorkflowRuleConfig rule : section.rules()) {
      Object answer = answers.get(rule.ruleKey());
      if (answer == null) {
        continue;
      }

      boolean isSafetyGate =
          "SAFETY_GATE".equalsIgnoreCase(rule.ruleType())
              || "SAFETY_GATE".equalsIgnoreCase(section.ruleType())
              || (rule.metadata() != null
                  && "HARD_STOP".equalsIgnoreCase((String) rule.metadata().get("risk_action")));

      if (isSafetyGate) {
        // For safety gate, TRUE / HAZARD / FAIL indicates a critical safety hazard
        if (Boolean.TRUE.equals(answer)
            || "HAZARD".equalsIgnoreCase(String.valueOf(answer))
            || "FAIL".equalsIgnoreCase(String.valueOf(answer))
            || "YES".equalsIgnoreCase(String.valueOf(answer))) {
          return RuleEvaluationResult.hardSafetyViolation(
              rule.displayName() + " failed: " + answer);
        }
      } else {
        // For standard inspection / test, FALSE / FAIL / DEFECT indicates a defect
        if (Boolean.FALSE.equals(answer)
            || "FAIL".equalsIgnoreCase(String.valueOf(answer))
            || "DEFECT".equalsIgnoreCase(String.valueOf(answer))
            || "NO".equalsIgnoreCase(String.valueOf(answer))) {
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

  private List<WorkflowSectionConfig> createDefaultSections() {
    List<WorkflowSectionConfig> list = new ArrayList<>();
    list.add(new WorkflowSectionConfig("initial-evidence", "Initial Evidence", "PHOTO", true, 1, Collections.emptyList()));
    list.add(new WorkflowSectionConfig("identification", "Device Identification", "CHECKLIST", true, 2, Collections.emptyList()));
    list.add(new WorkflowSectionConfig("safety-gate", "Safety Gate", "SAFETY_GATE", true, 3, Collections.emptyList()));
    list.add(new WorkflowSectionConfig("visual-inspection", "Visual Inspection", "INSPECTION_POINT", true, 4, Collections.emptyList()));
    list.add(new WorkflowSectionConfig("functional-test", "Functional Testing", "TEST_CASE", true, 5, Collections.emptyList()));
    list.add(new WorkflowSectionConfig("performance-validation", "Performance Validation", "TEST_CASE", true, 6, Collections.emptyList()));
    list.add(new WorkflowSectionConfig("final-quality-gate", "Final Quality Gate", "QUALITY_GATE", true, 7, Collections.emptyList()));
    return list;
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
