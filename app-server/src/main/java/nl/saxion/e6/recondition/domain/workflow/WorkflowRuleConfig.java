package nl.saxion.e6.recondition.domain.workflow;

import nl.saxion.e6.recondition.domain.PhotoRequiredType;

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
 * @param photoRequired Photo policy, or null for no photo requirement
 */
public record WorkflowRuleConfig(
    String ruleKey,
    String ruleType,
    String displayName,
    String description,
    Boolean lockJobOnUnacceptableOutcome,
    Boolean fixable,
    String correctiveAction,
    PhotoRequiredType photoRequired) {
  public WorkflowRuleConfig {
    if (lockJobOnUnacceptableOutcome == null) lockJobOnUnacceptableOutcome = false;
  }
}
