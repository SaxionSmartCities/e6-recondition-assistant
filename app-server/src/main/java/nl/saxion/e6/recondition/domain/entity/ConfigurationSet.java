package nl.saxion.e6.recondition.domain.entity;

import nl.saxion.e6.recondition.domain.*;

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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.util.HashSet;
import java.util.Set;

/**
 * Represents a logical container for configuration versions targeting either a device type or a
 * device family. Supports global and organization-specific configurations.
 */
@Entity
@Table(
    name = "configuration_set",
    uniqueConstraints = {
      @UniqueConstraint(columnNames = {"device_type_id", "organization_id", "scope_type"}),
      @UniqueConstraint(columnNames = {"device_family_id", "organization_id", "scope_type"})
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

  /** The device type targeted by this set, or null for a family-targeted set. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "device_type_id",
      foreignKey = @ForeignKey(name = "fk_config_set_device_type"))
  private DeviceType deviceType;

  /** The device family targeted by this set, or null for a type-targeted set. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "device_family_id",
      foreignKey = @ForeignKey(name = "fk_config_set_device_family"))
  private DeviceFamily deviceFamily;

  /** Determines whether the listed device types are included or excluded for a family set. */
  @Enumerated(EnumType.STRING)
  @Column(name = "applicability_mode")
  private ApplicabilityModeType applicabilityMode;

  /** Device types included or excluded by the applicability mode of a family set. */
  @ManyToMany(fetch = FetchType.LAZY)
  @JoinTable(
      name = "configuration_set_device_type",
      joinColumns = @JoinColumn(name = "configuration_set_id"),
      inverseJoinColumns = @JoinColumn(name = "device_type_id"))
  private Set<DeviceType> applicabilityDeviceTypes = new HashSet<>();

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

  public DeviceFamily getDeviceFamily() {
    return deviceFamily;
  }

  public void setDeviceFamily(DeviceFamily deviceFamily) {
    this.deviceFamily = deviceFamily;
  }

  public ApplicabilityModeType getApplicabilityMode() {
    return applicabilityMode;
  }

  public void setApplicabilityMode(ApplicabilityModeType applicabilityMode) {
    this.applicabilityMode = applicabilityMode;
  }

  public Set<DeviceType> getApplicabilityDeviceTypes() {
    return applicabilityDeviceTypes;
  }

  public void setApplicabilityDeviceTypes(Set<DeviceType> applicabilityDeviceTypes) {
    this.applicabilityDeviceTypes = applicabilityDeviceTypes;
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
