package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.HashSet;
import java.util.Set;

/**
 * Represents a configurable device family (e.g., 'Vacuum Cleaners', 'Dishwashers'). Acts as the
 * base for defining reconditioning workflows and associated rules.
 */
@Entity
@Table(name = "device_family")
public class DeviceFamily extends AbstractIdentifiable<Long> {

  /** Unique identifier for the device family, this is the UNU-key. */
  @Id private Long id;

  /** The display name of the category. */
  @NotNull
  @Size(max = 64)
  @Column(name = "display_name")
  private String displayName;

  /** The description of the category, using examples etc. */
  @Size(max = 256)
  @Column(name = "explanation")
  private String explanation;

  /**
   * The new WEEE Directive categorization. Since August 15, 2018, all electronics are grouped into
   * these broader categories based primarily on physical size and type, rather than function.
   */
  @NotNull
  @Size(max = 64)
  @Column(name = "weee_6")
  private String categoryEu6;

  /**
   * The old WEEE Directive categorization. This closed-list system was used prior to 2018 and
   * required products to fit into one of ten specific, rigid groups.
   */
  @NotNull
  @Size(max = 64)
  @Column(name = "weee_10")
  private String categoryEu10;

  /** Is this a standard category or a professional equipment category? */
  @NotNull
  @Column(name = "standard")
  private boolean standard;

  /** Set of rule definitions associated with this device family. */
  @OneToMany(mappedBy = "deviceFamily", fetch = FetchType.LAZY)
  private Set<Rule> rules = new HashSet<>();

  /** Set of device types belonging to this family. */
  @OneToMany(mappedBy = "deviceFamily", fetch = FetchType.LAZY)
  private Set<DeviceType> deviceTypes = new HashSet<>();

  /** Risk characteristics potentially relevant to this family. */
  @ManyToMany(fetch = FetchType.LAZY)
  @JoinTable(
      name = "risk_characteristic_device_family",
      joinColumns = @JoinColumn(name = "device_family_id"),
      inverseJoinColumns = @JoinColumn(name = "risk_characteristic_id"))
  private Set<RiskCharacteristic> riskCharacteristics = new HashSet<>();

  public DeviceFamily() {
  }

  public DeviceFamily(Integer id) {
    super();
    this.id = Long.valueOf(id);
  }

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public String getExplanation() {
    return explanation;
  }

  public void setExplanation(String explanation) {
    this.explanation = explanation;
  }

  public String getCategoryEu6() {
    return categoryEu6;
  }

  public void setCategoryEu6(String categoryEu6) {
    this.categoryEu6 = categoryEu6;
  }

  public String getCategoryEu10() {
    return categoryEu10;
  }

  public void setCategoryEu10(String categoryEu10) {
    this.categoryEu10 = categoryEu10;
  }

  public boolean isStandard() {
    return standard;
  }

  public void setStandard(boolean standard) {
    this.standard = standard;
  }

  public Set<Rule> getRules() {
    return rules;
  }

  public void setRules(Set<Rule> rules) {
    this.rules = rules;
  }

  public Set<DeviceType> getDeviceTypes() {
    return deviceTypes;
  }

  public void setDeviceTypes(Set<DeviceType> deviceTypes) {
    this.deviceTypes = deviceTypes;
  }

  public Set<RiskCharacteristic> getRiskCharacteristics() {
    return riskCharacteristics;
  }

  public void setRiskCharacteristics(Set<RiskCharacteristic> riskCharacteristics) {
    this.riskCharacteristics = riskCharacteristics;
  }
}
