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
 * Represents a logical container for configuration versions related to a specific device family and
 * organization. Supports layered configuration by allowing global base configurations and
 * organization-specific overrides.
 */
@Entity
@Table(
    name = "configuration_set",
    uniqueConstraints = {
      @UniqueConstraint(columnNames = {"organization_id", "scope_type", "name"})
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

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** The organization this configuration set belongs to. Null for global base configurations. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_config_set_organization"))
  private Organization organization;

  /** Display name of the configuration set. */
  @Column(nullable = false)
  private String name;

  /** The scope type of the configuration set (e.g., 'GLOBAL', 'ORGANIZATION', 'SITE'). */
  @Enumerated(EnumType.STRING)
  @Column(name = "scope_type", nullable = false)
  private ConfigSetScopeType scopeType;

  /** The device types this configuration set serves. */
  @ManyToMany
  @JoinTable(
      name = "configuration_set_device_type",
      joinColumns = @JoinColumn(name = "configuration_set_id"),
      inverseJoinColumns = @JoinColumn(name = "device_type_id"),
      foreignKey = @ForeignKey(name = "fk_config_set_device_type_config_set"),
      inverseForeignKey = @ForeignKey(name = "fk_config_set_device_type_device_type"))
  private Set<DeviceType> deviceTypes = new HashSet<>();

  /** Audit information for the configuration set. */
  @Embedded private Audit audit;

  /** Informative string about included variants in this group. */
  @Column(name = "included_variants")
  private String includedVariants;

  /** Informative string about excluded variants in this group. */
  @Column(name = "excluded_variants")
  private String excludedVariants;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public ConfigSetScopeType getScopeType() {
    return scopeType;
  }

  public void setScopeType(ConfigSetScopeType scopeType) {
    this.scopeType = scopeType;
  }

  public Set<DeviceType> getDeviceTypes() {
    return deviceTypes;
  }

  public void setDeviceTypes(Set<DeviceType> deviceTypes) {
    this.deviceTypes = deviceTypes;
  }

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }

  public int getVersion() {
    return version;
  }

  public String getIncludedVariants() {
    return includedVariants;
  }

  public void setIncludedVariants(String includedVariants) {
    this.includedVariants = includedVariants;
  }

  public String getExcludedVariants() {
    return excludedVariants;
  }

  public void setExcludedVariants(String excludedVariants) {
    this.excludedVariants = excludedVariants;
  }
}
