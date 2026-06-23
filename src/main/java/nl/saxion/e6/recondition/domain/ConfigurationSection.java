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
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.ArrayList;
import java.util.List;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;
import nl.saxion.e6.recondition.domain.support.Audit;
import nl.saxion.e6.recondition.domain.support.AuditListener;
import nl.saxion.e6.recondition.domain.support.Auditable;

/**
 * Defines a logical section within a configuration version. Sections can have different override
 * modes like INHERIT, REPLACE, or MERGE.
 */
@Entity
@Table(name = "configuration_section")
@EntityListeners(AuditListener.class)
public class ConfigurationSection extends AbstractIdentifiable<Long> implements Auditable {

  /** Unique identifier for the configuration section. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_section_id_seq")
  @SequenceGenerator(
      name = "configuration_section_id_seq",
      sequenceName = "configuration_section_id_seq",
      allocationSize = 1)
  private Long id;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** The configuration version this section belongs to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "configuration_version_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_section_version"))
  private ConfigurationVersion configurationVersion;

  /** The definition for this section, providing its name and type. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "config_section_definition_name",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_section_definition"))
  private ConfigSectionDefinition definition;

  /** The mode used to resolve overrides (e.g., INHERIT, REPLACE, MERGE, APPEND, LOCKED). */
  @Enumerated(EnumType.STRING)
  @Column(name = "override_mode", nullable = false)
  private OverrideModeType overrideMode;

  /** Whether this section is required in the resolved configuration. */
  @Column(name = "is_required")
  private Boolean isRequired = true;

  /** The order in which the section should be processed or displayed. */
  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  /** Audit information for the configuration section. */
  @Embedded private Audit audit;

  /** List of rules linked to this configuration section. */
  @OneToMany(mappedBy = "configurationSection")
  private List<ConfigSectionRule> rules = new ArrayList<>();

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

  public ConfigSectionDefinition getDefinition() {
    return definition;
  }

  public void setDefinition(ConfigSectionDefinition definition) {
    this.definition = definition;
  }

  public OverrideModeType getOverrideMode() {
    return overrideMode;
  }

  public void setOverrideMode(OverrideModeType overrideMode) {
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

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }

  public List<ConfigSectionRule> getRules() {
    return rules;
  }

  public void setRules(List<ConfigSectionRule> rules) {
    this.rules = rules;
  }
}
