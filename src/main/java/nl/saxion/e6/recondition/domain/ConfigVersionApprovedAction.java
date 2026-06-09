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
@Table(name = "config_version_approved_action")
public class ConfigVersionApprovedAction {

  @EmbeddedId
  private ConfigVersionRuleId id;

  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("configurationVersionId")
  @JoinColumn(name = "configuration_version_id")
  private ConfigurationVersion configurationVersion;

  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("definitionId")
  @JoinColumn(name = "approved_action_definition_id")
  private ApprovedActionDefinition approvedActionDefinition;

  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  @Column(name = "allowed_roles")
  private String allowedRoles;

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

  public ApprovedActionDefinition getApprovedActionDefinition() {
    return approvedActionDefinition;
  }

  public void setApprovedActionDefinition(ApprovedActionDefinition approvedActionDefinition) {
    this.approvedActionDefinition = approvedActionDefinition;
  }

  public Integer getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(Integer sortOrder) {
    this.sortOrder = sortOrder;
  }

  public String getAllowedRoles() {
    return allowedRoles;
  }

  public void setAllowedRoles(String allowedRoles) {
    this.allowedRoles = allowedRoles;
  }
}
