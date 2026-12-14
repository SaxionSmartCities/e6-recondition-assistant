package nl.saxion.e6.recondition.domain.workflow;


/**
 * Configured rule within a workflow section.
 *
 * @param ruleKey Unique rule key identifier
 * @param ruleType Type of rule
 * @param displayName Display label for the rule
 * @param description Detailed rule description or question
 * @param fixable Whether the rule is fixable
 * @param correctiveAction Corrective instruction, if applicable
 * @param photoRequired Whether a defect requires a photo
 */
public record WorkflowRuleConfig(
    String ruleKey,
    String ruleType,
    String displayName,
    String description,
    Boolean fixable,
    String correctiveAction,
    Boolean photoRequired) {
  public WorkflowRuleConfig {
    if (photoRequired == null) photoRequired = false;
  }
}
