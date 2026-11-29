package nl.saxion.e6.recondition.service;

import java.util.List;
import java.util.Map;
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
      int completed, JobStatus status, StepAction action) {}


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
        if ("APPROVED_ACTION".equalsIgnoreCase(type) && !yes(answer)) throw new IllegalArgumentException("Approved action must be confirmed");
        if ("SAFETY_GATE".equalsIgnoreCase(type) && yes(answer)
            && (rule.metadata() == null || !(rule.metadata().get("risk_action") instanceof String risk)
            || !"LOCK_JOB".equalsIgnoreCase(risk))) throw new IllegalStateException("Unsupported safety risk action");
      }
    } else if (answers != null && !answers.isEmpty()) throw new IllegalArgumentException("Section-only actions do not accept answers");
    boolean conditionalPhoto = rule != null && "ON_UNACCEPTABLE_OUTCOME".equals(photoPolicy(rule))
        && (("SAFETY_GATE".equalsIgnoreCase(rule.ruleType()) && yes(answer))
            || ("INSPECTION_POINT".equalsIgnoreCase(rule.ruleType()) && no(answer)));
    if ((current.photoRequired() || conditionalPhoto) && (submission.assetReferences() == null || submission.assetReferences().isEmpty()))
      throw new IllegalArgumentException("Photo evidence is mandatory");
    if (state.corrective()) return action(new State(state.jobId(), state.section(), state.rule(), false, true,
        state.completed(), state.status(), current), config, true);
    if (rule != null && "SAFETY_GATE".equalsIgnoreCase(rule.ruleType()) && yes(answer)) {
      return escalation(state, "safety-escalation-review", "Safety Gate Lock",
          "Critical safety violation detected: " + rule.displayName() + " failed: " + answer + ". Awaiting supervisor resolution.");
    }
    if (rule != null && "INSPECTION_POINT".equalsIgnoreCase(rule.ruleType()) && no(answer)) {
      String reason = rule.displayName() + " defect identified";
      Map<String, Object> metadata = rule.metadata();
      Object fixable = metadata == null ? null : metadata.get("fixable");
      Object instruction = metadata == null ? null : metadata.get("corrective_action");
      if (!state.retest() && (Boolean.TRUE.equals(fixable) || "true".equalsIgnoreCase(String.valueOf(fixable)))
          && instruction instanceof String text && !text.isBlank()) {
        StepRulePrompt prompt = new StepRulePrompt("corrective-fix-confirm", "APPROVED_ACTION",
            "Confirm Corrective Action Applied", text, Map.of());
        StepAction next = new StepAction(state.jobId(), "corrective-actions", "Corrective Action: " + section.displayName(),
            "Apply recommended repair for " + reason + " before retesting.", "ACTION_CONFIRM", true, false,
            List.of(prompt), state.status(), null, current.actionRevision() + 1);
        return new State(state.jobId(), state.section(), state.rule(), true, true, state.completed(), state.status(), next);
      }
      return escalation(state, "escalation-review", "Defect Escalation",
          "Unresolved defect detected: " + reason + ". Awaiting supervisor review.");
    }
    return advance(config, state, state.completed() + 1);
  }

  public static State resolve(WorkflowConfig config, State state, EscalationResolution resolution) {
    if (state.status() != JobStatus.AWAITING_SUPERVISOR || resolution == null
        || resolution.supervisorId() == null || resolution.supervisorId() <= 0
        || resolution.justificationText() == null || resolution.justificationText().isBlank()
        || resolution.decision() == null || !List.of("UNLOCK_AND_PROCEED", "RETRY_STEP", "SCRAP_DEVICE").contains(resolution.decision())) return state;
    State resumed = new State(state.jobId(), state.section(), state.rule(), false, false,
        state.completed(), JobStatus.IN_PROGRESS, state.action());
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
    State next = new State(state.jobId(), section, rule, false, false, completed, state.status(), state.action());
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
      prompts = List.of(new StepRulePrompt(rule.ruleKey(), rule.ruleType(), rule.displayName(), rule.description(), rule.metadata()));
      photo = "YES".equals(photoPolicy(rule));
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
        stepType, section.required(), photo, prompts, state.status(), null, revision(state));
    return new State(state.jobId(), state.section(), state.rule(), state.corrective(), state.retest(), state.completed(), state.status(), next);
  }

  private static State escalation(State state, String key, String title, String instruction) {
    return terminal(state, JobStatus.AWAITING_SUPERVISOR, key, title, instruction, "ACTION_CONFIRM", null);
  }

  private static State terminal(State state, JobStatus status, String key, String title, String instruction, String type, String message) {
    StepAction next = new StepAction(state.jobId(), key, title, instruction, type,
        status == JobStatus.AWAITING_SUPERVISOR, false, List.of(), status, message, revision(state));
    return new State(state.jobId(), state.section(), state.rule(), state.corrective(), state.retest(), state.completed(), status, next);
  }

  private static long revision(State state) { return state.action() == null ? 1 : state.action().actionRevision() + 1; }
  private static String photoPolicy(WorkflowRuleConfig rule) {
    Object policy = rule.metadata() == null ? null : rule.metadata().get("photo_required");
    if (policy == null) return "NO";
    if (policy instanceof String value && List.of("YES", "NO", "ON_UNACCEPTABLE_OUTCOME").contains(value)) return value;
    throw new IllegalArgumentException("Unsupported photo policy for rule: " + rule.ruleKey());
  }
  private static boolean yes(Object value) { return Boolean.TRUE.equals(value) || "YES".equalsIgnoreCase(String.valueOf(value)) || "TRUE".equalsIgnoreCase(String.valueOf(value)); }
  private static boolean no(Object value) { return Boolean.FALSE.equals(value) || "NO".equalsIgnoreCase(String.valueOf(value)) || "FALSE".equalsIgnoreCase(String.valueOf(value)); }
}