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
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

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
public class ConfigurationVersion {

  /** Unique identifier for the configuration version. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_version_id_seq")
  @SequenceGenerator(
      name = "configuration_version_id_seq",
      sequenceName = "configuration_version_id_seq",
      allocationSize = 1)
  private Long id;

  /** The configuration set this version belongs to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "configuration_set_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_version_set"))
  private ConfigurationSet configurationSet;

  /** The version number, unique within the configuration set. */
  @Column(name = "version_number", nullable = false)
  private Integer versionNumber;

  /**
   * Status of the version (e.g., 'DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'PUBLISHED', 'RETIRED').
   */
  @Column(nullable = false)
  private String status;

  /** Timestamp from which this version is considered effective. */
  @Column(name = "effective_from")
  private OffsetDateTime effectiveFrom;

  /** Timestamp until which this version is considered effective. */
  @Column(name = "effective_to")
  private OffsetDateTime effectiveTo;

  /** The user who created this version. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "created_by_user_id",
      foreignKey = @ForeignKey(name = "fk_config_version_creator"))
  private User createdBy;

  /** The user who approved this version. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "approved_by_user_id",
      foreignKey = @ForeignKey(name = "fk_config_version_approver"))
  private User approvedBy;

  /** Timestamp when this version was approved. */
  @Column(name = "approved_at")
  private OffsetDateTime approvedAt;

  /** Timestamp when this version was published. */
  @Column(name = "published_at")
  private OffsetDateTime publishedAt;

  /** Summary of changes introduced in this version. */
  @Column(name = "change_summary")
  private String changeSummary;

  /** List of safety gates linked to this configuration version. */
  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigVersionSafetyGate> safetyGates = new ArrayList<>();

  /** List of inspection points linked to this configuration version. */
  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigVersionInspectionPoint> inspectionPoints = new ArrayList<>();

  /** List of approved actions linked to this configuration version. */
  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigVersionApprovedAction> approvedActions = new ArrayList<>();

  /** Timestamp when the configuration version record was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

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

  public Integer getVersionNumber() {
    return versionNumber;
  }

  public void setVersionNumber(Integer versionNumber) {
    this.versionNumber = versionNumber;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public OffsetDateTime getEffectiveFrom() {
    return effectiveFrom;
  }

  public void setEffectiveFrom(OffsetDateTime effectiveFrom) {
    this.effectiveFrom = effectiveFrom;
  }

  public OffsetDateTime getEffectiveTo() {
    return effectiveTo;
  }

  public void setEffectiveTo(OffsetDateTime effectiveTo) {
    this.effectiveTo = effectiveTo;
  }

  public User getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(User createdBy) {
    this.createdBy = createdBy;
  }

  public User getApprovedBy() {
    return approvedBy;
  }

  public void setApprovedBy(User approvedBy) {
    this.approvedBy = approvedBy;
  }

  public OffsetDateTime getApprovedAt() {
    return approvedAt;
  }

  public void setApprovedAt(OffsetDateTime approvedAt) {
    this.approvedAt = approvedAt;
  }

  public OffsetDateTime getPublishedAt() {
    return publishedAt;
  }

  public void setPublishedAt(OffsetDateTime publishedAt) {
    this.publishedAt = publishedAt;
  }

  public String getChangeSummary() {
    return changeSummary;
  }

  public void setChangeSummary(String changeSummary) {
    this.changeSummary = changeSummary;
  }

  public List<ConfigVersionSafetyGate> getSafetyGates() {
    return safetyGates;
  }

  public void setSafetyGates(List<ConfigVersionSafetyGate> safetyGates) {
    this.safetyGates = safetyGates;
  }

  public List<ConfigVersionInspectionPoint> getInspectionPoints() {
    return inspectionPoints;
  }

  public void setInspectionPoints(List<ConfigVersionInspectionPoint> inspectionPoints) {
    this.inspectionPoints = inspectionPoints;
  }

  public List<ConfigVersionApprovedAction> getApprovedActions() {
    return approvedActions;
  }

  public void setApprovedActions(List<ConfigVersionApprovedAction> approvedActions) {
    this.approvedActions = approvedActions;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
