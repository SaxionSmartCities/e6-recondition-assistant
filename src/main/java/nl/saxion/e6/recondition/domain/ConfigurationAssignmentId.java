package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embeddable;

/** Composite key for the many-to-many relationship between ConfigurationSet and DeviceType. */
@Embeddable
public record ConfigurationAssignmentId(Long configurationSetId, Long deviceTypeId) {}
