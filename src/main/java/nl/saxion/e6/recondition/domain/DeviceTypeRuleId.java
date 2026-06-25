package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embeddable;

/** Composite primary key for DeviceTypeRule entity. */
@Embeddable
public record DeviceTypeRuleId(Long ruleDefinitionId, Long deviceTypeId) {}
