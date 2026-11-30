package nl.saxion.e6.recondition.domain.workflow;

import java.util.List;

/**
 * Configured section in the reconditioning workflow.
 *
 * @param sectionKey Unique key of the section definition (e.g. initial-evidence, safety-gate)
 * @param displayName Human-readable section name
 * @param ruleType Type of rules in this section (e.g. SAFETY_GATE, INSPECTION_POINT, APPROVED_ACTION)
 * @param rules Ordered list of rules configured for this section
 */
public record WorkflowSectionConfig(
    String sectionKey,
    String displayName,
    String ruleType,
    List<WorkflowRuleConfig> rules) {
  public WorkflowSectionConfig(String sectionKey, String displayName, String ruleType,
      boolean required, int sortOrder, List<WorkflowRuleConfig> rules) {
    this(sectionKey, displayName, ruleType, rules);
  }
}
