package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embeddable;

@Embeddable
public record RuleDefinitionMediaAssetId(Long ruleDefinitionId, Long mediaAssetId) {}
