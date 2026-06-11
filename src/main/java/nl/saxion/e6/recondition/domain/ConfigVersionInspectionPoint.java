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
 * Links a configuration version to its inspection points. Defines the order and potential local
 * overrides for inspection points within a version.
 */
@Entity
@Table(name = "config_version_inspection_point")
public class ConfigVersionInspectionPoint {

  /** Composite primary key consisting of configuration version ID and definition ID. */
  @EmbeddedId private ConfigVersionRuleId id;

  /** The configuration version this link belongs to. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("configurationVersionId")
  @JoinColumn(
      name = "configuration_version_id",
      foreignKey = @ForeignKey(name = "fk_cv_inspection_point_version"))
  private ConfigurationVersion configurationVersion;

  /** The inspection point definition being linked. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("definitionId")
  @JoinColumn(
      name = "inspection_point_definition_id",
      foreignKey = @ForeignKey(name = "fk_cv_inspection_point_definition"))
  private InspectionPointDefinition inspectionPointDefinition;

  /** The order in which the inspection point should be presented. */
  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  /** Whether this link represents a local override of a base configuration. */
  @Column(name = "is_local_override")
  private Boolean isLocalOverride = false;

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

  public InspectionPointDefinition getInspectionPointDefinition() {
    return inspectionPointDefinition;
  }

  public void setInspectionPointDefinition(InspectionPointDefinition inspectionPointDefinition) {
    this.inspectionPointDefinition = inspectionPointDefinition;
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
}
