package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/**
 * Links a rule definition to a media asset. Defines which media assets (photos, videos, etc.) are
 * associated with a specific rule. Multiple assets can be associated with the same rule,
 * distinguised by their usage role.
 */
@Entity
@Table(name = "rule_definition_media_reference")
public class RuleDefinitionMediaReference {

  /** Unique identifier for the media reference. */
  @Id
  @GeneratedValue(
      strategy = GenerationType.SEQUENCE,
      generator = "rule_definition_media_reference_id_seq")
  @SequenceGenerator(
      name = "rule_definition_media_reference_id_seq",
      sequenceName = "rule_definition_media_reference_id_seq",
      allocationSize = 1)
  private Long id;

  /** The rule definition this media reference belongs to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "rule_definition_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rule_media_rule"))
  private RuleDefinition ruleDefinition;

  /** The media asset being referenced. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "media_asset_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rule_media_asset"))
  private MediaAsset mediaAsset;

  /** The role or purpose of this media asset in the section (e.g., 'INSTRUCTION', 'REFERENCE'). */
  @Column(name = "usage_role", nullable = false)
  private String usageRole;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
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
