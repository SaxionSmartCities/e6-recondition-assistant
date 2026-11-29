package nl.saxion.e6.recondition.domain.workflow;

import java.util.Map;

/**
 * Configured rule within a workflow section.
 *
 * @param ruleKey Unique rule key identifier
 * @param ruleType Type of rule
 * @param displayName Display label for the rule
 * @param description Detailed rule description or question
 * @param metadata Type-specific metadata (e.g. risk_action, choices, thresholds, photo_required)
 */
public record WorkflowRuleConfig(
    String ruleKey,
    String ruleType,
    String displayName,
    String description,
    Map<String, Object> metadata) {}
