package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "config_version_inspection_point")
public class ConfigVersionInspectionPoint {

  @EmbeddedId
  private ConfigVersionRuleId id;

  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("configurationVersionId")
  @JoinColumn(name = "configuration_version_id")
  private ConfigurationVersion configurationVersion;

  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("definitionId")
  @JoinColumn(name = "inspection_point_definition_id")
  private InspectionPointDefinition inspectionPointDefinition;

  @Column(name = "sort_order")
  private Integer sortOrder = 0;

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
