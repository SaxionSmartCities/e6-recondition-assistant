package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Embeddable;

/**
 * Composite key for a rule's media reference.
 *
 * @param ruleId identifier of the rule
 * @param mediaAssetId identifier of the media asset
 */
@Embeddable
public record RuleMediaAssetId(Long ruleId, Long mediaAssetId) {}
