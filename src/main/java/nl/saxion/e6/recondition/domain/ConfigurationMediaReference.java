package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

@Entity
@Table(name = "configuration_media_reference")
public class ConfigurationMediaReference {

  @Id
  @GeneratedValue(
      strategy = GenerationType.SEQUENCE,
      generator = "configuration_media_reference_id_seq")
  @SequenceGenerator(
      name = "configuration_media_reference_id_seq",
      sequenceName = "configuration_media_reference_id_seq",
      allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "configuration_version_id", nullable = false)
  private ConfigurationVersion configurationVersion;

  @Column(name = "section_key", nullable = false)
  private String sectionKey;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "media_asset_id", nullable = false)
  private MediaAsset mediaAsset;

  @Column(name = "usage_role", nullable = false)
  private String usageRole;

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

  public String getSectionKey() {
    return sectionKey;
  }

  public void setSectionKey(String sectionKey) {
    this.sectionKey = sectionKey;
  }

  public MediaAsset getMediaAsset() {
    return mediaAsset;
  }

  public void setMediaAsset(MediaAsset mediaAsset) {
    this.mediaAsset = mediaAsset;
  }

  public String getUsageRole() {
    return usageRole;
  }

  public void setUsageRole(String usageRole) {
    this.usageRole = usageRole;
  }
}
