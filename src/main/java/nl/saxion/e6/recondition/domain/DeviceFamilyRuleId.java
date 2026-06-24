package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embeddable;

/** Composite primary key for DeviceFamilyRule entity. */
@Embeddable
public record DeviceFamilyRuleId(Long ruleDefinitionId, Long deviceFamilyId) {}
