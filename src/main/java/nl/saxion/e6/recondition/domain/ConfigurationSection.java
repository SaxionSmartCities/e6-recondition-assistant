package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;

/**
 * Defines a logical section within a configuration version. Sections can have different override
 * modes like INHERIT, REPLACE, or MERGE.
 */
@Entity
@Table(name = "configuration_section")
public class ConfigurationSection extends AbstractIdentifiable<Long> {

  /** Unique identifier for the configuration section. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_section_id_seq")
  @SequenceGenerator(
      name = "configuration_section_id_seq",
      sequenceName = "configuration_section_id_seq",
      allocationSize = 1)
  private Long id;

  /** The configuration version this section belongs to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "configuration_version_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_section_version"))
  private ConfigurationVersion configurationVersion;

  /** Stable identifier for the section (e.g., 'safety', 'inspection'). */
  @Column(name = "section_key", nullable = false)
  private String sectionKey;

  /** The type of the section, defining its structure and content. */
  @Column(name = "section_type", nullable = false)
  private String sectionType;

  /**
   * The mode used to resolve overrides (e.g., 'INHERIT', 'REPLACE', 'MERGE', 'APPEND', 'LOCKED').
   */
  @Column(name = "override_mode", nullable = false)
  private String overrideMode;

  /** Whether this section is required in the resolved configuration. */
  @Column(name = "is_required")
  private Boolean isRequired = true;

  /** The order in which the section should be processed or displayed. */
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
