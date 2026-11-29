package nl.saxion.e6.recondition.domain.workflow;

import java.util.Map;

/**
 * Rule prompt presented to the operator in a step.
 *
 * @param ruleKey Unique rule identifier
 * @param ruleType Type of rule (e.g. SAFETY_GATE, INSPECTION_POINT, APPROVED_ACTION)
 * @param promptText Primary prompt or question text
 * @param description Optional detailed guidance text
 * @param metadata Additional JSON metadata configuring UI behavior or validation
 */
public record StepRulePrompt(
    String ruleKey,
    String ruleType,
    String promptText,
    String description,
    Map<String, Object> metadata) {}
