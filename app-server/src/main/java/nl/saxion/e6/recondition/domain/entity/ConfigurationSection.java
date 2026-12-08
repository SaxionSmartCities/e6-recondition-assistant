package nl.saxion.e6.recondition.domain.entity;

import nl.saxion.e6.recondition.domain.OverrideModeType;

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
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Defines a logical section within a configuration version. Sections can have different override
 * modes like INHERIT, REPLACE, or MERGE.
 */
@Entity
@Table(name = "configuration_section")
@EntityListeners(AuditListener.class)
public class  ConfigurationSection extends AbstractIdentifiable<Long> implements Auditable {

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
      name = "section_definition",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_section_definition"))
  private ConfigSectionDefinition sectionDefinition;

  /** The mode used to resolve overrides (e.g., INHERIT, REPLACE, MERGE, APPEND, LOCKED). */
  @Enumerated(EnumType.STRING)
  @Column(name = "override_mode", nullable = false)
  private OverrideModeType overrideMode;

  /**
   * Whether this section is required in the resolved configuration.
   *
   * <p>In the layered configuration model, a section marked as required must be present in the
   * final effective configuration. This acts as a governance constraint: even if an organization
   * overrides a global base section, they must provide content for it if it is marked as required.
   * This is also used by the UI to prevent deletion of mandatory sections.
   */
  @Column(name = "required")
  private Boolean required = false;

  /** The order in which the section should be processed or displayed. */
  @Column(name = "sort_order")
  private Integer sortOrder = 0;

  /** Lower score cutoff for this section. */
  @Column(name = "score_lower_cutoff")
  private BigDecimal scoreLowerCutoff;

  /** Upper score cutoff for this section. */
  @Column(name = "score_upper_cutoff")
  private BigDecimal scoreUpperCutoff;

  /** Whether to scrap when all scored rules in this section fail. */
  @Column(name = "scrap_on_all_scored_rules_fail")
  private Boolean scrapOnAllScoredRulesFail;

  public BigDecimal getScoreLowerCutoff() { return scoreLowerCutoff; }
  public void setScoreLowerCutoff(BigDecimal value) { scoreLowerCutoff = value; }
  public BigDecimal getScoreUpperCutoff() { return scoreUpperCutoff; }
  public void setScoreUpperCutoff(BigDecimal value) { scoreUpperCutoff = value; }
  public Boolean getScrapOnAllScoredRulesFail() { return scrapOnAllScoredRulesFail; }
  public void setScrapOnAllScoredRulesFail(Boolean value) { scrapOnAllScoredRulesFail = value; }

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

  public ConfigSectionDefinition getSectionDefinition() {
    return sectionDefinition;
  }

  public void setSectionDefinition(ConfigSectionDefinition definition) {
    this.sectionDefinition = definition;
  }

  public OverrideModeType getOverrideMode() {
    return overrideMode;
  }

  public void setOverrideMode(OverrideModeType overrideMode) {
    this.overrideMode = overrideMode;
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

  public int getVersion() {
    return version;
  }

  public Boolean getRequired() {
    return required;
  }

  public void setRequired(Boolean required) {
    this.required = required;
  }
}
