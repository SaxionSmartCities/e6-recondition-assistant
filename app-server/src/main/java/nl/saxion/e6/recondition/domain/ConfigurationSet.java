package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

/**
 * Represents a logical container for configuration versions related to a specific device family and
 * organization. Supports layered configuration by allowing global base configurations and
 * organization-specific overrides.
 */
@Entity
@Table(
    name = "configuration_set",
    uniqueConstraints = {
      @UniqueConstraint(columnNames = {"device_type_id", "organization_id", "scope_type"})
    })
@EntityListeners(AuditListener.class)
public class ConfigurationSet extends AbstractIdentifiable<Long> implements Auditable {

  /** Unique identifier for the configuration set. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_set_id_seq")
  @SequenceGenerator(
      name = "configuration_set_id_seq",
      sequenceName = "configuration_set_id_seq",
      allocationSize = 1)
  private Long id;

  @Version
  @Column(name = "record_version", nullable = false)
  private long version;

  public long getVersion() {
    return version;
  }

  /** The device type this configuration set applies to. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "device_type_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_set_device_type"))
  private DeviceType deviceType;

  /** The organization this configuration set belongs to. Null for global base configurations. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_config_set_organization"))
  private Organization organization;

  /** Display name of the configuration set. */
  @Column(name = "display_name", nullable = false)
  private String displayName;

  /** The scope type of the configuration set (e.g., 'GLOBAL', 'ORGANIZATION', 'SITE'). */
  @Enumerated(EnumType.STRING)
  @Column(name = "scope_type", nullable = false)
  private ConfigSetScopeType scopeType;

  /** Audit information for the configuration set. */
  @Embedded private Audit audit;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public DeviceType getDeviceType() {
    return deviceType;
  }

  public void setDeviceType(DeviceType deviceType) {
    this.deviceType = deviceType;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String name) {
    this.displayName = name;
  }

  public ConfigSetScopeType getScopeType() {
    return scopeType;
  }

  public void setScopeType(ConfigSetScopeType scopeType) {
    this.scopeType = scopeType;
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
