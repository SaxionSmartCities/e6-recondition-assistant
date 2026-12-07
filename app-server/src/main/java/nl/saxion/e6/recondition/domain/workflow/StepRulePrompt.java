package nl.saxion.e6.recondition.domain.workflow;


/**
 * Rule prompt presented to the operator in a step.
 *
 * @param ruleKey Unique rule identifier
 * @param ruleType Type of rule (e.g. SAFETY_GATE, INSPECTION_POINT, APPROVED_ACTION)
 * @param promptText Primary prompt or question text
 * @param description Optional detailed guidance text
 * @param lockJobOnUnacceptableOutcome Whether an unacceptable result locks the job
 * @param fixable Whether the rule is fixable
 * @param correctiveAction Corrective instruction, if applicable
 * @param photoRequired Whether a defect requires a photo
 * @param lockedOutcomeMessage Optional guidance for a locked unacceptable outcome
 */
public record StepRulePrompt(
    String ruleKey,
    String ruleType,
    String promptText,
    String description,
    Boolean lockJobOnUnacceptableOutcome,
    Boolean fixable,
    String correctiveAction,
    Boolean photoRequired,
    String lockedOutcomeMessage,
    Boolean safetyRelated) {
  public StepRulePrompt {
    if (photoRequired == null) photoRequired = false;
    if (safetyRelated == null) safetyRelated = false;
  }

  public StepRulePrompt(String ruleKey, String ruleType, String promptText, String description,
      Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction,
      Boolean photoRequired,
      String lockedOutcomeMessage) {
    this(ruleKey, ruleType, promptText, description, lockJobOnUnacceptableOutcome, fixable,
        correctiveAction, photoRequired, lockedOutcomeMessage, false);
  }

  public StepRulePrompt(String ruleKey, String ruleType, String promptText, String description,
      Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction,
      Boolean photoRequired) {
    this(ruleKey, ruleType, promptText, description, lockJobOnUnacceptableOutcome, fixable,
        correctiveAction, photoRequired, null);
  }
}
