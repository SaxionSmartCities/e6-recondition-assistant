package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/**
 * Links a configuration version to its safety gates. Allows for ordering and version-specific
 * overrides of safety gate metadata.
 */
@Entity
@Table(name = "config_version_safety_gate")
public class ConfigVersionSafetyGate {

  /** Composite primary key consisting of configuration version ID and definition ID. */
  @EmbeddedId private ConfigVersionRuleId id;

  /** The configuration version this link belongs to. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("configurationVersionId")
  @JoinColumn(
      name = "configuration_version_id",
      foreignKey = @ForeignKey(name = "fk_cv_safety_gate_version"))
  private ConfigurationVersion configurationVersion;

  /** The safety gate definition being linked. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("definitionId")
  @JoinColumn(
      name = "safety_gate_definition_id",
      foreignKey = @ForeignKey(name = "fk_cv_safety_gate_definition"))
  private SafetyGateDefinition safetyGateDefinition;

  /** The order in which the safety gate should be presented. */
  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  /** Whether this link represents a local override of a base configuration. */
  @Column(name = "is_local_override")
  private Boolean isLocalOverride = false;

  /** Optional JSON context for minor context-specific tweaks to the safety gate. */
  @Column(name = "override_context", columnDefinition = "jsonb")
  private String overrideContext;

  public ConfigVersionRuleId getId() {
    return id;
  }

  public void setId(ConfigVersionRuleId id) {
    this.id = id;
  }

  public ConfigurationVersion getConfigurationVersion() {
    return configurationVersion;
  }

  public void setConfigurationVersion(ConfigurationVersion configurationVersion) {
    this.configurationVersion = configurationVersion;
  }

  public SafetyGateDefinition getSafetyGateDefinition() {
    return safetyGateDefinition;
  }

  public void setSafetyGateDefinition(SafetyGateDefinition safetyGateDefinition) {
    this.safetyGateDefinition = safetyGateDefinition;
  }

  public Integer getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(Integer sortOrder) {
    this.sortOrder = sortOrder;
  }

  public Boolean getIsLocalOverride() {
    return isLocalOverride;
  }

  public void setIsLocalOverride(Boolean localOverride) {
    isLocalOverride = localOverride;
  }

  public String getOverrideContext() {
    return overrideContext;
  }

  public void setOverrideContext(String overrideContext) {
    this.overrideContext = overrideContext;
  }
}
