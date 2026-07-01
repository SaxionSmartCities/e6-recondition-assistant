package nl.saxion.e6.recondition.domain;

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
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
  private OffsetDateTime effectiveFrom;

  /** Timestamp until which this version is considered effective. */
  @Column(name = "effective_to")
  private OffsetDateTime effectiveTo;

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

  /** Informative string about included variants in this group. */
  @Column(name = "included_variants")
  private String includedVariants;

  /** Informative string about excluded variants in this group. */
  @Column(name = "excluded_variants")
  private String excludedVariants;

  /** Audit information for the configuration version. */
  @Embedded private Audit audit;
  
  /** List of configuration sections belonging to this version. */
  @OneToMany(mappedBy = "configurationVersion")
  private List<ConfigurationSection> configurationSections = new ArrayList<>();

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

  public ConfigVersionStateType getStatus() {
    return status;
  }

  public void setStatus(ConfigVersionStateType status) {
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

  public String getIncludedVariants() {
    return includedVariants;
  }

  public void setIncludedVariants(String includedVariants) {
    this.includedVariants = includedVariants;
  }

  public String getExcludedVariants() {
    return excludedVariants;
  }

  public void setExcludedVariants(String excludedVariants) {
    this.excludedVariants = excludedVariants;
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
