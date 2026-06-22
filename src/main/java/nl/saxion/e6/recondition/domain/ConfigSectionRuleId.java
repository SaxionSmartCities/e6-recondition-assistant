package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embeddable;

/** Composite key for linking configuration sections to rule definitions. */
@Embeddable
public record ConfigSectionRuleId(Long configurationSectionId, Long ruleDefinitionId) {}
