package nl.saxion.e6.recondition.domain.entity;

import jakarta.enterprise.inject.Vetoed;
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedAttributeNode;
import jakarta.persistence.NamedEntityGraph;
import jakarta.persistence.NamedSubgraph;
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.HashSet;
import java.util.Set;

/** Description of the type of the device, e.g. "TV", "Smart Phone, Toaster". */
@Entity
@NamedEntityGraph(name = DeviceType.DEFAULT_GRAPH)
@NamedEntityGraph(
    name = DeviceType.DEVICE_FAMILY,
    attributeNodes = {
      @NamedAttributeNode(value = "displayName"),
      @NamedAttributeNode(value = "deviceFamily", subgraph = "subgraph.deviceFamily"),
    },
    subgraphs = {
      @NamedSubgraph(
          name = "subgraph.deviceFamily",
          attributeNodes = {
            @NamedAttributeNode(value = "displayName"),
          })
    })
@Table(
    name = "device_type",
    uniqueConstraints = {
      // The database constraint should ignore the case.
      @UniqueConstraint(
          name = "cs_device_type_unique",
          columnNames = {"service_hub_urn"})
    })
@Vetoed
@SequenceGenerator(
    name = "device_type_id_seq",
    sequenceName = "device_type_id_seq",
    allocationSize = 1,
    initialValue = 50)
@Cacheable(true)
public class DeviceType extends AbstractIdentifiable<Long> {
  /** Name of the default entity graph. */
  public static final String DEFAULT_GRAPH = "device-type-default-graph";
  /** Name of the entity graph including the device family. */
  public static final String DEVICE_FAMILY = "device-type-family-graph";

  /** Generated identifier of the device type. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "device_type_id_seq")
  private Long id;

  /** The optional device type urn in the Service Hub. */
  @Size(max = 64)
  @Column(name = "service_hub_urn")
  private String serviceHubUrn;

  /** The device type as displayed in the GUI. */
  @NotNull
  @Size(max = 64)
  @Column(name = "display_name")
  private String displayName;

  /** Family to which this device type belongs. */
  @JoinColumn(name = "device_family", foreignKey = @ForeignKey(name = "device_type_family_fk"))
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  public DeviceFamily deviceFamily;

  /** Configuration sets associated with this device type. */
  @OneToMany(mappedBy = "deviceType", fetch = FetchType.LAZY)
  private Set<ConfigurationSet> configurationSets = new HashSet<>();

  /** Risk characteristic overrides associated with this device type. */
  @OneToMany(mappedBy = "deviceType", fetch = FetchType.LAZY)
  private Set<RiskCharacteristicDeviceType> riskCharacteristicOverrides = new HashSet<>();

  @Override
  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getServiceHubUrn() {
    return serviceHubUrn;
  }

  public void setServiceHubUrn(String serviceHubUrn) {
    this.serviceHubUrn = serviceHubUrn;
  }

  public DeviceFamily getDeviceFamily() {
    return deviceFamily;
  }

  public void setDeviceFamily(DeviceFamily deviceFamily) {
    this.deviceFamily = deviceFamily;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public Set<ConfigurationSet> getConfigurationSets() {
    return configurationSets;
  }

  public void setConfigurationSets(Set<ConfigurationSet> configurationSets) {
    this.configurationSets = configurationSets;
  }

  public Set<RiskCharacteristicDeviceType> getRiskCharacteristicOverrides() {
    return riskCharacteristicOverrides;
  }

  public void setRiskCharacteristicOverrides(
      Set<RiskCharacteristicDeviceType> riskCharacteristicOverrides) {
    this.riskCharacteristicOverrides = riskCharacteristicOverrides;
  }

  @Override
  public String toString() {
    return "DeviceType{"
        + "id='"
        + id
        + '\''
        + ", displayName='"
        + displayName
        + '\''
        + ", deviceFamily="
        + deviceFamily.getId()
        + '}';
  }
}
