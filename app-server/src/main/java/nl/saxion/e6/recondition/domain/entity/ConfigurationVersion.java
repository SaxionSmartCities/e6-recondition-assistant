package nl.saxion.e6.recondition.domain.entity;

import nl.saxion.e6.recondition.domain.*;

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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable version record for a configuration set. Acts as a manifest that links to specific rule
 * definitions and stores governance metadata.
 */
@Entity
@Table(
    name = "configuration_version",
    uniqueConstraints = {
      @UniqueConstraint(columnNames = {"configuration_set_id", "version_number"})
    })
@EntityListeners(AuditListener.class)
public class ConfigurationVersion extends AbstractIdentifiable<Long> implements Auditable {

  /** Unique identifier for the configuration version. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_version_id_seq")
  @SequenceGenerator(
      name = "configuration_version_id_seq",
      sequenceName = "configuration_version_id_seq",
      allocationSize = 1)
  private Long id;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** The configuration set this version belongs to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "configuration_set_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_version_set"))
  private ConfigurationSet configurationSet;

  @Enumerated(EnumType.STRING)
  @Column(name = "applicability_mode")
  private ApplicabilityModeType applicabilityMode;

  @ManyToMany(fetch = FetchType.LAZY)
  @JoinTable(
      name = "configuration_version_device_type",
      joinColumns = @JoinColumn(name = "configuration_version_id"),
      inverseJoinColumns = @JoinColumn(name = "device_type_id"))
  private Set<DeviceType> applicabilityDeviceTypes = new HashSet<>();

  /** The version number, unique within the configuration set. */
  @Column(name = "version_number", nullable = false)
  private Integer versionNumber;

  /**
   * Status of the version (e.g., 'DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'PUBLISHED', 'RETIRED').
   */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ConfigVersionStateType status;

  /** Timestamp from which this version is considered effective. */
  @Column(name = "effective_from")
  private Instant effectiveFrom;

  /** Timestamp until which this version is considered effective. */
  @Column(name = "effective_to")
  private Instant effectiveTo;

  /** The user who approved this version. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "approved_by_user_id",
      foreignKey = @ForeignKey(name = "fk_config_version_approver"))
  private User approvedBy;

  /** Timestamp when this version was approved. */
  @Column(name = "approved_at")
  private Instant approvedAt;

  /** Timestamp when this version was published. */
  @Column(name = "published_at")
  private Instant publishedAt;

  /** Summary of changes introduced in this version. */
  @Column(name = "change_summary")
  private String changeSummary;

  /** Optional JSON metadata for type-specific properties. */
  @Column(name = "metadata", columnDefinition = "jsonb")
  @JdbcTypeCode(SqlTypes.JSON)
  private Map<String, Object> metadata;

  /** The version of the metadata schema used for this configuration. */
  @Column(name = "schema_version")
  private String schemaVersion;

  @Column(name = "intake_photo_required")
  private Boolean intakePhotoRequired;

  @Column(name = "final_photo_required")
  private Boolean finalPhotoRequired;

  public Boolean getIntakePhotoRequired() { return intakePhotoRequired; }
  public void setIntakePhotoRequired(Boolean value) { intakePhotoRequired = value; }
  public Boolean getFinalPhotoRequired() { return finalPhotoRequired; }
  public void setFinalPhotoRequired(Boolean value) { finalPhotoRequired = value; }

  /** Audit information for the configuration version. */
  @Embedded private Audit audit;

  /** List of configuration sections belonging to this version. */
  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigurationSection> configurationSections = new ArrayList<>();

  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigurationMediaAsset> mediaReferences = new ArrayList<>();

  public List<ConfigurationMediaAsset> getMediaReferences() {
    return mediaReferences;
  }


  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public ConfigurationSet getConfigurationSet() {
    return configurationSet;
  }

  public void setConfigurationSet(ConfigurationSet configurationSet) {
    this.configurationSet = configurationSet;
  }

  public ApplicabilityModeType getApplicabilityMode() {
    return applicabilityMode;
  }

  public void setApplicabilityMode(ApplicabilityModeType applicabilityMode) {
    this.applicabilityMode = applicabilityMode;
  }

  public Set<DeviceType> getApplicabilityDeviceTypes() {
    return applicabilityDeviceTypes;
  }

  public void setApplicabilityDeviceTypes(Set<DeviceType> applicabilityDeviceTypes) {
    this.applicabilityDeviceTypes = applicabilityDeviceTypes;
  }

  public Integer getVersionNumber() {
    return versionNumber;
  }

  public void setVersionNumber(Integer versionNumber) {
    this.versionNumber = versionNumber;
  }

  public ConfigVersionStateType getStatus() {
    return status;
  }

  public void setStatus(ConfigVersionStateType status) {
    this.status = status;
  }

  public String getSchemaVersion() {
    return schemaVersion;
  }

  public void setSchemaVersion(String schemaVersion) {
    this.schemaVersion = schemaVersion;
  }

  public Instant getEffectiveFrom() {
    return effectiveFrom;
  }

  public void setEffectiveFrom(Instant effectiveFrom) {
    this.effectiveFrom = effectiveFrom;
  }

  public Instant getEffectiveTo() {
    return effectiveTo;
  }

  public void setEffectiveTo(Instant effectiveTo) {
    this.effectiveTo = effectiveTo;
  }

  public User getApprovedBy() {
    return approvedBy;
  }

  public void setApprovedBy(User approvedBy) {
    this.approvedBy = approvedBy;
  }

  public Instant getApprovedAt() {
    return approvedAt;
  }

  public void setApprovedAt(Instant approvedAt) {
    this.approvedAt = approvedAt;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public void setPublishedAt(Instant publishedAt) {
    this.publishedAt = publishedAt;
  }

  public String getChangeSummary() {
    return changeSummary;
  }

  public void setChangeSummary(String changeSummary) {
    this.changeSummary = changeSummary;
  }

  public Map<String, Object> getMetadata() {
    return metadata;
  }

  public void setMetadata(Map<String, Object> metadata) {
    this.metadata = metadata;
  }

  @Override
  public Audit getAudit() {
    return audit;
  }

  @Override
  public void setAudit(Audit audit) {
    this.audit = audit;
  }

  public int getVersion() {
    return version;
  }

  public List<ConfigurationSection> getConfigurationSections() {
    return configurationSections;
  }

  public void setConfigurationSections(List<ConfigurationSection> configurationSections) {
    this.configurationSections = configurationSections;
  }

}
