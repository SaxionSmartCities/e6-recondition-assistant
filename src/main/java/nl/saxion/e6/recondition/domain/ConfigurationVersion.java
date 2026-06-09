package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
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

@Entity
@Table(
    name = "configuration_version",
    uniqueConstraints = {
      @UniqueConstraint(columnNames = {"configuration_set_id", "version_number"})
    })
public class ConfigurationVersion {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_version_id_seq")
  @SequenceGenerator(
      name = "configuration_version_id_seq",
      sequenceName = "configuration_version_id_seq",
      allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "configuration_set_id", nullable = false)
  private ConfigurationSet configurationSet;

  @Column(name = "version_number", nullable = false)
  private Integer versionNumber;

  @Column(nullable = false)
  private String status;

  @Column(name = "effective_from")
  private OffsetDateTime effectiveFrom;

  @Column(name = "effective_to")
  private OffsetDateTime effectiveTo;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "created_by_user_id")
  private User createdBy;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "approved_by_user_id")
  private User approvedBy;

  @Column(name = "approved_at")
  private OffsetDateTime approvedAt;

  @Column(name = "published_at")
  private OffsetDateTime publishedAt;

  @Column(name = "change_summary")
  private String changeSummary;

  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigVersionSafetyGate> safetyGates = new ArrayList<>();

  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigVersionInspectionPoint> inspectionPoints = new ArrayList<>();

  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigVersionApprovedAction> approvedActions = new ArrayList<>();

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
