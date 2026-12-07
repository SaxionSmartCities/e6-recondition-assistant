package nl.saxion.e6.recondition.domain.workflow;


/**
 * Configured rule within a workflow section.
 *
 * @param ruleKey Unique rule key identifier
 * @param ruleType Type of rule
 * @param displayName Display label for the rule
 * @param description Detailed rule description or question
 * @param lockJobOnUnacceptableOutcome Whether an unacceptable result locks the job
 * @param fixable Whether the rule is fixable
 * @param correctiveAction Corrective instruction, if applicable
 * @param photoRequired Whether a defect requires a photo
 * @param lockedOutcomeMessage Optional guidance for a locked unacceptable outcome
 */
public record WorkflowRuleConfig(
    String ruleKey,
    String ruleType,
    String displayName,
    String description,
    Boolean lockJobOnUnacceptableOutcome,
    Boolean fixable,
    String correctiveAction,
    Boolean photoRequired,
    String lockedOutcomeMessage,
    Boolean safetyRelated) {
  public WorkflowRuleConfig {
    if (lockJobOnUnacceptableOutcome == null) lockJobOnUnacceptableOutcome = false;
    if (photoRequired == null) photoRequired = false;
    if (safetyRelated == null) safetyRelated = false;
  }

  public WorkflowRuleConfig(String ruleKey, String ruleType, String displayName, String description,
      Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction,
      Boolean photoRequired,
      String lockedOutcomeMessage) {
    this(ruleKey, ruleType, displayName, description, lockJobOnUnacceptableOutcome, fixable,
        correctiveAction, photoRequired, lockedOutcomeMessage, false);
  }

  public WorkflowRuleConfig(String ruleKey, String ruleType, String displayName, String description,
      Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction,
      Boolean photoRequired) {
    this(ruleKey, ruleType, displayName, description, lockJobOnUnacceptableOutcome, fixable,
        correctiveAction, photoRequired, null);
  }
}
