package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Embeddable;

/**
 * Composite key for a configuration version's media reference.
 *
 * @param configurationId identifier of the configuration version
 * @param mediaAssetId identifier of the media asset
 */
@Embeddable
public record ConfigurationMediaAssetId(Long configurationId, Long mediaAssetId) {}
