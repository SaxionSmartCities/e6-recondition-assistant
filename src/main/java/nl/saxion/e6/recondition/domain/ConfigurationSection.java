package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

@Entity
@Table(name = "configuration_section")
public class ConfigurationSection {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_section_id_seq")
  @SequenceGenerator(
      name = "configuration_section_id_seq",
      sequenceName = "configuration_section_id_seq",
      allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "configuration_version_id", nullable = false)
  private ConfigurationVersion configurationVersion;

  @Column(name = "section_key", nullable = false)
  private String sectionKey;

  @Column(name = "section_type", nullable = false)
  private String sectionType;

  @Column(name = "override_mode", nullable = false)
  private String overrideMode;

  @Column(name = "is_required")
  private Boolean isRequired = true;

  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public ConfigurationVersion getConfigurationVersion() {
    return configurationVersion;
  }

  public void setConfigurationVersion(ConfigurationVersion configurationVersion) {
    this.configurationVersion = configurationVersion;
  }

  public String getSectionKey() {
    return sectionKey;
  }

  public void setSectionKey(String sectionKey) {
    this.sectionKey = sectionKey;
  }

  public String getSectionType() {
    return sectionType;
  }

  public void setSectionType(String sectionType) {
    this.sectionType = sectionType;
  }

  public String getOverrideMode() {
    return overrideMode;
  }

  public void setOverrideMode(String overrideMode) {
    this.overrideMode = overrideMode;
  }

  public Boolean getIsRequired() {
    return isRequired;
  }

  public void setIsRequired(Boolean required) {
    isRequired = required;
  }

  public Integer getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(Integer sortOrder) {
    this.sortOrder = sortOrder;
  }
}
