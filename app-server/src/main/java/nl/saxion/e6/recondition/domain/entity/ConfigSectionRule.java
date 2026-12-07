package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Links a configuration section to its rules. Allows for ordering and section-specific overrides.
 */
@Entity
@Table(name = "config_section_rule")
public class ConfigSectionRule extends AbstractIdentifiable<ConfigSectionRuleId> {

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
  @MapsId("ruleId")
  @JoinColumn(name = "rule_id", foreignKey = @ForeignKey(name = "fk_cs_rule"))
  private Rule rule;

  /** The order in which the rule should be presented. */
  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  /** The weight of the score this rule contributes to the overall score.
   * Each rule contributes `1 × scoreWeight` on a pass and `0 × scoreWeight` on a fail;
   * the result is normalized to a 0–10 section score.
   */
  @Column(name = "score_weight")
  private BigDecimal scoreWeight;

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

  public Rule getRule() {
    return rule;
  }

  public void setRule(Rule rule) {
    this.rule = rule;
  }

  public Integer getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(Integer sortOrder) {
    this.sortOrder = sortOrder;
  }

  public BigDecimal getScoreWeight() {
    return scoreWeight;
  }

  public void setScoreWeight(BigDecimal scoreWeight) {
    this.scoreWeight = scoreWeight;
  }
}
