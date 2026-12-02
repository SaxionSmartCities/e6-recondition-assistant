package nl.saxion.e6.recondition.service;

import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.UnacceptableOutcomeType;
import nl.saxion.e6.recondition.domain.workflow.EscalationResolution;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.workflow.StepAction;
import nl.saxion.e6.recondition.domain.workflow.StepRulePrompt;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;

/** Pure decisions for the worker's current safe-progression behavior. */
public final class ReconditionerTransitions {
  private ReconditionerTransitions() {}

  /** All fields must be persisted together with the pinned configuration. */
  public record State(String jobId, int section, int rule, boolean corrective, boolean retest,
      int completed, JobStatus status, StepAction action, int sectionCompleted) {
    public State(String jobId, int section, int rule, boolean corrective, boolean retest,
        int completed, JobStatus status, StepAction action) {
      this(jobId, section, rule, corrective, retest, completed, status, action, 0);
    }
  }


  public static State start(String jobId, WorkflowConfig config) {
    if (config == null || config.sections() == null || config.sections().isEmpty()) {
      throw new IllegalArgumentException("Configuration must contain sections");
    }
    for (WorkflowSectionConfig section : config.sections()) {
      if (section == null || section.sectionKey() == null || section.sectionKey().isBlank()
          || ((section.rules() == null || section.rules().isEmpty())
              && !"PHOTO".equalsIgnoreCase(section.ruleType())
              && !"QUALITY_GATE".equalsIgnoreCase(section.ruleType()))
          || (section.rules() != null && section.rules().stream().anyMatch(r -> r == null))) {
        throw new IllegalArgumentException("Invalid configuration section");
      }
    }
    State initial = new State(jobId, 0, 0, false, false, 0, JobStatus.IN_PROGRESS, null);
    return action(initial, config, false);
  }

  public static State submit(WorkflowConfig config, State state, StepSubmission submission) {
    if (submission == null) throw new IllegalArgumentException("Step submission must not be null");
    StepAction current = state.action();
    if (state.status() != JobStatus.IN_PROGRESS || current == null) throw new IllegalStateException("Job is not in progress");
    if (!current.stepKey().equals(submission.stepKey()) || submission.actionRevision() == null
        || submission.actionRevision() != current.actionRevision()) throw new IllegalArgumentException("Stale or incorrect action");
    WorkflowSectionConfig section = config.sections().get(state.section());
    Map<String, Object> answers = submission.answers();
    WorkflowRuleConfig rule = null;
    Object answer = null;
    if (!current.rules().isEmpty()) {
      String key = current.rules().get(0).ruleKey();
      if (answers == null || answers.size() != 1 || !answers.containsKey(key) || answers.get(key) == null)
        throw new IllegalArgumentException("Expected current rule answer: " + key);
      answer = answers.get(key);
      if (state.corrective()) {
        if (!yes(answer)) throw new IllegalArgumentException("Corrective action must be confirmed");
      } else {
        rule = section.rules().get(state.rule());
        String type = rule.ruleType();
        if (!"SAFETY_GATE".equalsIgnoreCase(type) && !"INSPECTION_POINT".equalsIgnoreCase(type)
            && !"APPROVED_ACTION".equalsIgnoreCase(type)) throw new IllegalStateException("Unsupported rule type: " + type);
        if (!yes(answer) && !no(answer)) throw new IllegalArgumentException("Unsupported answer");
      }
    } else if (answers != null && !answers.isEmpty()) throw new IllegalArgumentException("Section-only actions do not accept answers");
    boolean unacceptable = rule != null && (("SAFETY_GATE".equalsIgnoreCase(rule.ruleType()) && yes(answer))
        || (("INSPECTION_POINT".equalsIgnoreCase(rule.ruleType()) || "APPROVED_ACTION".equalsIgnoreCase(rule.ruleType())) && no(answer)));
    boolean conditionalPhoto = rule != null && rule.photoRequired() == PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME
        && unacceptable;
    if ((current.photoRequired() || conditionalPhoto) && (submission.assetReferences() == null || submission.assetReferences().isEmpty()))
      throw new IllegalArgumentException("Photo evidence is mandatory");
    if (Boolean.TRUE.equals(submission.hazardReported())) {
      if (!unacceptable) throw new IllegalArgumentException("Hazard requires an unacceptable outcome");
      return stop(state, JobStatus.SAFETY_STOP, "safety-stop", "Safety Stop",
          "A technician or supervisor must attend: operator reported a hazard.");
    }
    if (state.corrective()) {
      if (submission.unacceptableResponse() != null)
        throw new IllegalArgumentException("Response requires an unacceptable outcome");
      return action(new State(state.jobId(), state.section(), state.rule(), false, true,
          state.completed(), state.status(), current, state.sectionCompleted()), config, true);
    }
    if (unacceptable && Boolean.TRUE.equals(rule.safetyRelated())) {
      return stop(state, JobStatus.SAFETY_STOP, "safety-stop", "Safety Stop",
          "A technician or supervisor must attend: " + rule.displayName());
    }
    if (submission.unacceptableResponse() != null) {
      if (!unacceptable) throw new IllegalArgumentException("Response requires an unacceptable outcome");
      UnacceptableOutcomeType response;
      try { response = UnacceptableOutcomeType.valueOf(submission.unacceptableResponse()); }
      catch (IllegalArgumentException e) { throw new IllegalArgumentException("Unsupported or disallowed unacceptable response"); }
      if (!rule.lockJobOnUnacceptableOutcome()) {
        switch (response) {
          case CORRECT_AND_RETEST:
            if (!"INSPECTION_POINT".equalsIgnoreCase(rule.ruleType()) || !Boolean.TRUE.equals(rule.fixable()))
              throw new IllegalArgumentException("Correction is not permitted for this rule");
            StepRulePrompt prompt = new StepRulePrompt("corrective-fix-confirm", "APPROVED_ACTION",
                "Confirm Corrective Action Applied", rule.correctiveAction(), false, null, null, null);
            StepAction next = new StepAction(state.jobId(), "corrective-actions", "Corrective Action: " + section.displayName(),
                "Apply recommended repair before retesting.", "ACTION_CONFIRM", true, false,
                List.of(prompt), state.status(), null, current.actionRevision() + 1, section.sectionKey(), section.displayName());
            return new State(state.jobId(), state.section(), state.rule(), true, false, state.completed(), state.status(), next,
                state.sectionCompleted());
          case ESCALATE: return stop(state, JobStatus.ESCALATED, "escalation-review", "Escalated",
              "A technician or supervisor must review: " + rule.displayName());
          case HOLD:
            if ("SAFETY_GATE".equalsIgnoreCase(rule.ruleType())) {
              state = action(new State(state.jobId(), state.section(), 0, false, false,
                  state.completed() - state.sectionCompleted(), state.status(), state.action(), 0), config, false);
            }
            return pause(state, state.action().actionRevision());
          case SCRAP: return terminal(state, JobStatus.SCRAPPED, "device-scrapped", "Device Scrapped",
              "Device marked as scrapped.", "TERMINATED", "Device scrapped.");
          case REJECT: return terminal(state, JobStatus.REJECTED, "device-rejected", "Device Rejected",
              "Device rejected.", "TERMINATED", "Device rejected.");
          default: throw new IllegalArgumentException("Unsupported or disallowed unacceptable response");
        }
      }
    }
    if (rule != null && "APPROVED_ACTION".equalsIgnoreCase(rule.ruleType()) && no(answer)) {
      if (rule.lockJobOnUnacceptableOutcome()) return escalation(state, "action-escalation-review", "Approved Action Lock",
          "Approved action not confirmed: " + rule.displayName() + ". Awaiting supervisor resolution.");
      throw new IllegalArgumentException("Approved action must be confirmed or an allowed response selected");
    }
    if (rule != null && "SAFETY_GATE".equalsIgnoreCase(rule.ruleType()) && yes(answer)) {
      if (!rule.lockJobOnUnacceptableOutcome()) throw new IllegalStateException("Unacceptable safety outcome handling is not supported");
      return escalation(state, "safety-escalation-review", "Safety Gate Lock",
          "Critical safety violation detected: " + rule.displayName() + " failed: " + answer + ". Awaiting supervisor resolution.");
    }
    if (rule != null && "INSPECTION_POINT".equalsIgnoreCase(rule.ruleType()) && no(answer)) {
      String reason = rule.displayName() + " defect identified";
      if (rule.lockJobOnUnacceptableOutcome()) {
        return escalation(state, "escalation-review", "Defect Escalation",
            "Unresolved defect detected: " + reason + ". Awaiting supervisor review.");
      }
      throw new IllegalStateException("Unacceptable inspection outcome handling is not supported");
    }
    return advance(config, state, state.completed() + 1);
  }

  public static State pause(State state, long revision) {
    if (state.status() != JobStatus.IN_PROGRESS || state.action() == null)
      throw new IllegalStateException("Job is not in progress");
    if (state.action().actionRevision() != revision) throw new IllegalArgumentException("Stale action");
    return changeStatus(state, JobStatus.ON_HOLD);
  }

  public static State resume(State state, long revision) {
    if (state.status() != JobStatus.ON_HOLD || state.action() == null)
      throw new IllegalStateException("Job is not on hold");
    if (state.action().actionRevision() != revision) throw new IllegalArgumentException("Stale action");
    return changeStatus(state, JobStatus.IN_PROGRESS);
  }

  private static State changeStatus(State state, JobStatus status) {
    var a = state.action();
    var next = new StepAction(a.jobId(), a.stepKey(), a.displayName(), a.instructionText(),
        a.stepType(), a.required(), a.photoRequired(), a.rules(), status, a.completionMessage(),
        revision(state), a.currentSectionKey(), a.currentSection(), a.reviewHandoff());
    return new State(state.jobId(), state.section(), state.rule(), state.corrective(), state.retest(),
        state.completed(), status, next, state.sectionCompleted());
  }

  public static State resolve(WorkflowConfig config, State state, EscalationResolution resolution) {
    if (!List.of(JobStatus.AWAITING_SUPERVISOR, JobStatus.SAFETY_STOP, JobStatus.ESCALATED).contains(state.status()) || resolution == null
        || resolution.supervisorId() == null || resolution.supervisorId() <= 0
        || resolution.justificationText() == null || resolution.justificationText().isBlank()
        || resolution.decision() == null || !List.of("UNLOCK_AND_PROCEED", "RETRY_STEP", "SCRAP_DEVICE").contains(resolution.decision())) return state;
    State resumed = new State(state.jobId(), state.section(), state.rule(), false, false,
        state.completed(), JobStatus.IN_PROGRESS, state.action(), state.sectionCompleted());
    return switch (resolution.decision()) {
      case "UNLOCK_AND_PROCEED" -> advance(config, resumed, state.completed());
      case "RETRY_STEP" -> action(resumed, config, false);
      default -> terminal(resumed, JobStatus.SCRAPPED, "device-scrapped", "Device Scrapped",
          "Device marked as scrapped by supervisor: " + resolution.justificationText(), "TERMINATED", "Device scrapped.");
    };
  }

  private static State advance(WorkflowConfig config, State state, int completed) {
    int section = state.section();
    int rule = state.rule() + 1;
    List<WorkflowRuleConfig> rules = config.sections().get(section).rules();
    if (rules == null || rule >= rules.size()) { section++; rule = 0; }
    int sectionCompleted = section == state.section()
        ? state.sectionCompleted() + completed - state.completed() : 0;
    State next = new State(state.jobId(), section, rule, false, false, completed, state.status(), state.action(), sectionCompleted);
    if (section == config.sections().size()) return terminal(next, JobStatus.COMPLETED, "job-completed",
        "Reconditioning Completed", "All reconditioning and inspection steps successfully completed.",
        "COMPLETED", "Device successfully reconditioned; grade not assessed.");
    return action(next, config, false);
  }

  private static State action(State state, WorkflowConfig config, boolean retest) {
    WorkflowSectionConfig section = config.sections().get(state.section());
    List<StepRulePrompt> prompts = List.of();
    boolean photo = false;
    if (section.rules() != null && !section.rules().isEmpty()) {
      WorkflowRuleConfig rule = section.rules().get(state.rule());
      prompts = List.of(new StepRulePrompt(rule.ruleKey(), rule.ruleType(), rule.displayName(), rule.description(),
          rule.lockJobOnUnacceptableOutcome(), rule.fixable(), rule.correctiveAction(), rule.photoRequired(),
          rule.lockedOutcomeMessage(), rule.safetyRelated()));
      photo = rule.photoRequired() == PhotoRequiredType.YES;
    }
    String type = section.ruleType();
    String stepType = "PHOTO".equalsIgnoreCase(type) || section.sectionKey().contains("evidence") ? "PHOTO"
        : "SAFETY_GATE".equalsIgnoreCase(type) || "QUESTION_YES_NO".equalsIgnoreCase(type) ? "QUESTION_YES_NO"
        : "APPROVED_ACTION".equalsIgnoreCase(type) ? "ACTION_CONFIRM"
        : "MULTI_CHOICE".equalsIgnoreCase(type) ? "MULTI_CHOICE" : "CHECKLIST";
    if (prompts.isEmpty()) {
      photo |= "PHOTO".equals(stepType) || section.sectionKey().contains("photo") || section.sectionKey().contains("evidence");
    }
    StepAction next = new StepAction(state.jobId(), section.sectionKey(), (retest ? "Retest: " : "") + section.displayName(),
        retest ? "Repeat verification after corrective action."
            : "APPROVED_ACTION".equalsIgnoreCase(type) && !prompts.isEmpty()
                ? prompts.get(0).description() : section.displayName() + " - Please follow instructions and record observations.",
        stepType, true, photo, prompts, state.status(), null, revision(state), section.sectionKey(), section.displayName());
    return new State(state.jobId(), state.section(), state.rule(), state.corrective(), state.retest(), state.completed(), state.status(), next, state.sectionCompleted());
  }

  private static State escalation(State state, String key, String title, String instruction) {
    return stop(state, JobStatus.AWAITING_SUPERVISOR, key, title, instruction);
  }

  private static State stop(State state, JobStatus status, String key, String title, String instruction) {
    StepAction next = new StepAction(state.jobId(), key, title, instruction, "ACTION_CONFIRM",
        true, false, state.action().rules(), status, null, revision(state),
        state.action().currentSectionKey(), state.action().currentSection());
    return new State(state.jobId(), state.section(), state.rule(), state.corrective(), state.retest(),
        state.completed(), status, next, state.sectionCompleted());
  }

  private static State terminal(State state, JobStatus status, String key, String title, String instruction, String type, String message) {
    StepAction next = new StepAction(state.jobId(), key, title, instruction, type,
        status == JobStatus.AWAITING_SUPERVISOR, false, List.of(), status, message, revision(state),
        status == JobStatus.COMPLETED ? null : state.action().currentSectionKey(),
        status == JobStatus.COMPLETED ? null : state.action().currentSection());
    return new State(state.jobId(), state.section(), state.rule(), state.corrective(), state.retest(), state.completed(), status, next, state.sectionCompleted());
  }

  private static long revision(State state) { return state.action() == null ? 1 : state.action().actionRevision() + 1; }
  private static boolean yes(Object value) { return Boolean.TRUE.equals(value) || "YES".equalsIgnoreCase(String.valueOf(value)) || "TRUE".equalsIgnoreCase(String.valueOf(value)); }
  private static boolean no(Object value) { return Boolean.FALSE.equals(value) || "NO".equalsIgnoreCase(String.valueOf(value)) || "FALSE".equalsIgnoreCase(String.valueOf(value)); }
}