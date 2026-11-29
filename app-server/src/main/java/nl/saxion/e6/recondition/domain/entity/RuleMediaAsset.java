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

/**
 * Links a rule definition to a media asset. Defines which media assets (photos, videos, etc.) are
 * associated with a specific rule. Multiple assets can be associated with the same rule,
 * distinguised by their usage role.
 */
@Entity
@Table(name = "rule_media_reference")
public class RuleMediaAsset extends AbstractIdentifiable<RuleMediaAssetId> {

  /** Unique identifier for the media reference. */
  @EmbeddedId private RuleMediaAssetId id;

  /** The rule definition this media reference belongs to. */
  @MapsId("ruleId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "rule_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rule_media_rule"))
  private Rule rule;

  /** The media asset being referenced. */
  @MapsId("mediaAssetId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "media_asset_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_rule_media_asset"))
  private MediaAsset mediaAsset;

  /** The role or purpose of this media asset in the section (e.g., 'INSTRUCTION', 'REFERENCE'). */
  @Column(name = "usage_role", nullable = false)
  private String usageRole;

  public RuleMediaAssetId getId() {
    return id;
  }

  public void setId(RuleMediaAssetId id) {
    this.id = id;
  }

  public MediaAsset getMediaAsset() {
    return mediaAsset;
  }

  public void setMediaAsset(MediaAsset mediaAsset) {
    this.mediaAsset = mediaAsset;
  }

  public Rule getRule() {
    return rule;
  }

  public void setRule(Rule rule) {
    this.rule = rule;
  }

  public String getUsageRole() {
    return usageRole;
  }

  public void setUsageRole(String usageRole) {
    this.usageRole = usageRole;
  }
}
