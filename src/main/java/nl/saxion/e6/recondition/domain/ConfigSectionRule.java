package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.support.Audit;
import nl.saxion.e6.recondition.domain.support.AuditListener;
import nl.saxion.e6.recondition.domain.support.Auditable;

/**
 * Links a configuration section to its rules. Allows for ordering and section-specific overrides.
 */
@Entity
@Table(name = "config_section_rule")
@EntityListeners(AuditListener.class)
public class ConfigSectionRule implements Auditable {

  /** Composite primary key consisting of configuration section ID and definition ID. */
  @EmbeddedId private ConfigSectionRuleId id;

  /** The configuration section this link belongs to. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("configurationSectionId")
  @JoinColumn(
      name = "configuration_section_id",
      foreignKey = @ForeignKey(name = "fk_cs_rule_section"))
  private ConfigurationSection configurationSection;

  /** The rule definition being linked. */
  @ManyToOne(fetch = FetchType.LAZY)
  @MapsId("ruleDefinitionId")
  @JoinColumn(name = "rule_definition_id", foreignKey = @ForeignKey(name = "fk_cs_rule_definition"))
  private RuleDefinition ruleDefinition;

  /** The order in which the rule should be presented. */
  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  /** Audit information for the link. */
  @Embedded private Audit audit;

  public ConfigSectionRuleId getId() {
    return id;
  }

  public void setId(ConfigSectionRuleId id) {
    this.id = id;
  }

  public ConfigurationSection getConfigurationSection() {
    return configurationSection;
  }

  public void setConfigurationSection(ConfigurationSection configurationSection) {
    this.configurationSection = configurationSection;
  }

  public RuleDefinition getRuleDefinition() {
    return ruleDefinition;
  }

  public void setRuleDefinition(RuleDefinition ruleDefinition) {
    this.ruleDefinition = ruleDefinition;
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
}
