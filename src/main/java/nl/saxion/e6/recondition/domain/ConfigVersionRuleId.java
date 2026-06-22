package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embeddable;

/** Composite key for linking configuration versions to rule definitions. */
@Embeddable
public record ConfigVersionRuleId(Long configurationVersionId, Long ruleDefinitionId) {}
