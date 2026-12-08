package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Embeddable;

/**
 * Composite key for linking configuration sections to rule definitions.
 *
 * @param configurationSectionId identifier of the configuration section
 * @param ruleId identifier of the rule
 */
@Embeddable
public record ConfigSectionRuleId(Long configurationSectionId, Long ruleId) {}
