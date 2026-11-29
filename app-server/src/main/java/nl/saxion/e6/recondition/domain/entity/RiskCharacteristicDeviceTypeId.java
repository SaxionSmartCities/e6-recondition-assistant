package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Embeddable;

/** Composite key for a device type's risk characteristic override. */
@Embeddable
public record RiskCharacteristicDeviceTypeId(Long deviceTypeId, Long riskCharacteristicId) {}