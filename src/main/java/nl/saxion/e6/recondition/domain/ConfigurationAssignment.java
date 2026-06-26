package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/**
 * First-class entity representing the many-to-many relationship between ConfigurationSet and
 * DeviceType.
 */
@Entity
@Table(name = "configuration_assignment")
@EntityListeners(AuditListener.class)
public class ConfigurationAssignment extends AbstractIdentifiable<ConfigurationAssignmentId>
    implements Auditable {

  @EmbeddedId private ConfigurationAssignmentId id;

  /** The configuration set being assigned. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @MapsId("configurationSetId")
  @JoinColumn(
      name = "configuration_set_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_ca_configuration_set"))
  private ConfigurationSet configurationSet;

  /** The device type this configuration set is assigned to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @MapsId("deviceTypeId")
  @JoinColumn(
      name = "device_type_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_ca_device_type"))
  private DeviceType deviceType;

  /** Audit information for the assignment. */
  @Embedded private Audit audit;

  @Override
  public ConfigurationAssignmentId getId() {
    return id;
  }

  @Override
  public void setId(ConfigurationAssignmentId id) {
    this.id = id;
  }

  public ConfigurationSet getConfigurationSet() {
    return configurationSet;
  }

  public void setConfigurationSet(ConfigurationSet configurationSet) {
    this.configurationSet = configurationSet;
  }

  public DeviceType getDeviceType() {
    return deviceType;
  }

  public void setDeviceType(DeviceType deviceType) {
    this.deviceType = deviceType;
  }

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }
}
