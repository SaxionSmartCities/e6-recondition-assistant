package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.HashSet;
import java.util.Set;

/**
 * Represents a group of device types that share common configuration requirements. Allows for
 * grouping multiple device types and assigning configuration sets to them.
 */
@Entity
@Table(name = "device_type_group")
@EntityListeners(AuditListener.class)
public class DeviceTypeGroup extends AbstractIdentifiable<Long> implements Auditable {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "device_type_group_id_seq")
  @SequenceGenerator(
      name = "device_type_group_id_seq",
      sequenceName = "device_type_group_id_seq",
      allocationSize = 1)
  private Long id;

  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** A name of the group */
  @Column(nullable = false)
  private String name;

  /** Informative string about included variants in this group. */
  @Column(name = "included_variants")
  private String includedVariants;

  /** Informative string about excluded variants in this group. */
  @Column(name = "excluded_variants")
  private String excludedVariants;

  @ManyToMany
  @JoinTable(
      name = "device_type_group_member",
      joinColumns = @JoinColumn(name = "device_type_group_id"),
      inverseJoinColumns = @JoinColumn(name = "device_type_id"))
  private Set<DeviceType> deviceTypes = new HashSet<>();

  @OneToMany(mappedBy = "deviceTypeGroup")
  private Set<ConfigurationSet> configurationSets = new HashSet<>();

  /** The organization this group belongs to. Null for global base configurations. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "organization_id",
      foreignKey = @ForeignKey(name = "fk_device_type_group_organization"))
  private Organization organization;

  @Embedded private Audit audit;

  @Override
  public Long getId() {
    return id;
  }

  @Override
  public void setId(Long id) {
    this.id = id;
  }

  public int getVersion() {
    return version;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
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

  public Set<DeviceType> getDeviceTypes() {
    return deviceTypes;
  }

  public void setDeviceTypes(Set<DeviceType> deviceTypes) {
    this.deviceTypes = deviceTypes;
  }

  public Set<ConfigurationSet> getConfigurationSets() {
    return configurationSets;
  }

  public void setConfigurationSets(Set<ConfigurationSet> configurationSets) {
    this.configurationSets = configurationSets;
  }

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }
}
