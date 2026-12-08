package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Embeddable;

/**
 * Composite key for a device type's risk characteristic override.
 *
 * @param deviceTypeId identifier of the device type
 * @param riskCharacteristicId identifier of the risk characteristic
 */
@Embeddable
public record RiskCharacteristicDeviceTypeId(Long deviceTypeId, Long riskCharacteristicId) {}