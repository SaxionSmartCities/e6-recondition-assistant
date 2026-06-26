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

/**
 * Links a configuration version to a media asset. Defines which media assets (photos, videos, etc.)
 * are associated with specific configuration sections.
 */
@Entity
@Table(name = "configuration_media_reference")
@EntityListeners(AuditListener.class)
public class ConfigurationMediaAsset extends AbstractIdentifiable<ConfigurationMediaAssetId>
    implements Auditable {

  /** Unique identifier for the media reference. */
  @EmbeddedId private ConfigurationMediaAssetId id;

  /** Audit information for the media reference. */
  @Embedded private Audit audit;

  /** The configuration version this media reference belongs to. */
  @MapsId("configurationId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "configuration_version_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_media_version"))
  private ConfigurationVersion configurationVersion;

  /** The media asset being referenced. */
  @MapsId("mediaAssetId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "media_asset_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_media_asset"))
  private MediaAsset mediaAsset;

  /** The definition for the configuration section this media asset is associated with. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "section_definition",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_media_section_def"))
  private ConfigSectionDefinition sectionDefinition;

  /**
   * The rule definition this override applies to, if any. If null, the media applies to the entire
   * section.
   */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "rule_definition_id", foreignKey = @ForeignKey(name = "fk_config_media_rule"))
  private RuleDefinition ruleDefinition;

  /** The role or purpose of this media asset in the section (e.g., 'INSTRUCTION', 'REFERENCE'). */
  @Column(name = "usage_role", nullable = false)
  private String usageRole;

  public ConfigurationMediaAssetId getId() {
    return id;
  }

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }

  public void setId(ConfigurationMediaAssetId id) {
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

  public void setSectionDefinition(ConfigSectionDefinition sectionDefinition) {
    this.sectionDefinition = sectionDefinition;
  }

  public MediaAsset getMediaAsset() {
    return mediaAsset;
  }

  public void setMediaAsset(MediaAsset mediaAsset) {
    this.mediaAsset = mediaAsset;
  }

  public RuleDefinition getRuleDefinition() {
    return ruleDefinition;
  }

  public void setRuleDefinition(RuleDefinition ruleDefinition) {
    this.ruleDefinition = ruleDefinition;
  }

  public String getUsageRole() {
    return usageRole;
  }

  public void setUsageRole(String usageRole) {
    this.usageRole = usageRole;
  }
}
