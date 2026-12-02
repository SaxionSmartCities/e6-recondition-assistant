package nl.saxion.e6.recondition.domain.workflow;

import nl.saxion.e6.recondition.domain.PhotoRequiredType;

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
 * @param photoRequired Photo policy, or null for no photo requirement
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
    PhotoRequiredType photoRequired,
    String lockedOutcomeMessage,
    Boolean safetyRelated) {
  public StepRulePrompt {
    if (safetyRelated == null) safetyRelated = false;
  }

  public StepRulePrompt(String ruleKey, String ruleType, String promptText, String description,
      Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction,
      PhotoRequiredType photoRequired,
      String lockedOutcomeMessage) {
    this(ruleKey, ruleType, promptText, description, lockJobOnUnacceptableOutcome, fixable,
        correctiveAction, photoRequired, lockedOutcomeMessage, false);
  }

  public StepRulePrompt(String ruleKey, String ruleType, String promptText, String description,
      Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction,
      PhotoRequiredType photoRequired) {
    this(ruleKey, ruleType, promptText, description, lockJobOnUnacceptableOutcome, fixable,
        correctiveAction, photoRequired, null);
  }
}
