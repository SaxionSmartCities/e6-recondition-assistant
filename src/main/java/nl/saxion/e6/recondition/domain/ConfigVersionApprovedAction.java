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
 * Links a configuration version to its approved actions. Allows for ordering and version-specific
 * role requirements.
 */
@Entity
@Table(name = "config_version_approved_action")
public class ConfigVersionApprovedAction {

  /** Composite primary key consisting of configuration version ID and definition ID. */
  @EmbeddedId private ConfigVersionRuleId id;

  /** The configuration version this link belongs to. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("configurationVersionId")
  @JoinColumn(
      name = "configuration_version_id",
      foreignKey = @ForeignKey(name = "fk_cv_approved_action_version"))
  private ConfigurationVersion configurationVersion;

  /** The approved action definition being linked. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("definitionId")
  @JoinColumn(
      name = "approved_action_definition_id",
      foreignKey = @ForeignKey(name = "fk_cv_approved_action_definition"))
  private ApprovedActionDefinition approvedActionDefinition;

  /** The order in which the action should be presented. */
  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  /** Roles allowed to perform this action in the context of this configuration version. */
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
