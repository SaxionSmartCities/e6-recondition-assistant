package nl.saxion.e6.recondition.domain.entity;

import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;

import jakarta.enterprise.inject.Vetoed;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;

/** A device-type-specific inclusion or exclusion of a potential risk. */
@Entity
@Table(name = "risk_characteristic_device_type")
@Vetoed
public class RiskCharacteristicDeviceType extends AbstractIdentifiable<RiskCharacteristicDeviceTypeId> {
  /** Composite identifier of the device type and characteristic. */
  @EmbeddedId private RiskCharacteristicDeviceTypeId id;

  /** Device type to which the override applies. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @MapsId("deviceTypeId")
  @JoinColumn(name = "device_type_id", nullable = false)
  private DeviceType deviceType;

  /** Risk characteristic affected by the override. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @MapsId("riskCharacteristicId")
  @JoinColumn(name = "risk_characteristic_id", nullable = false)
  private RiskCharacteristic riskCharacteristic;

  /** Inclusion or exclusion action for the characteristic. */
  @NotNull
  @Enumerated(EnumType.STRING)
  @Column(name = "override_action", nullable = false, length = 7)
  private RiskCharacteristicOverrideAction overrideAction;

  @Override
  public RiskCharacteristicDeviceTypeId getId() {
    return id;
  }

  @Override
  public void setId(RiskCharacteristicDeviceTypeId id) {
    this.id = id;
  }

  public DeviceType getDeviceType() {
    return deviceType;
  }

  public void setDeviceType(DeviceType deviceType) {
    this.deviceType = deviceType;
  }

  public RiskCharacteristic getRiskCharacteristic() {
    return riskCharacteristic;
  }

  public void setRiskCharacteristic(RiskCharacteristic riskCharacteristic) {
    this.riskCharacteristic = riskCharacteristic;
  }

  public RiskCharacteristicOverrideAction getOverrideAction() {
    return overrideAction;
  }

  public void setOverrideAction(RiskCharacteristicOverrideAction overrideAction) {
    this.overrideAction = overrideAction;
  }
}