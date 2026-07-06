package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embeddable;

@Embeddable
public record ConfigurationMediaAssetId(Long configurationId, Long mediaAssetId) {}
