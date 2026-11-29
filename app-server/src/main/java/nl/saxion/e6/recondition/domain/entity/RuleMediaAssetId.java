package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Embeddable;

@Embeddable
public record RuleMediaAssetId(Long ruleId, Long mediaAssetId) {}
