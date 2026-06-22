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
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;

import java.time.OffsetDateTime;

/** Immutable audit log for configuration changes. */
@Entity
@Table(name = "configuration_change_log")
public class ConfigurationChangeLog extends AbstractIdentifiable<Long> {

  /** Unique identifier for the change log entry. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_change_log_id_seq")
  @SequenceGenerator(
      name = "configuration_change_log_id_seq",
      sequenceName = "configuration_change_log_id_seq",
      allocationSize = 1)
  private Long id;

  /** The configuration version affected by this change. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "configuration_version_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_config_changelog_version"))
  private ConfigurationVersion configurationVersion;

  /** The type of action performed (e.g., 'DRAFT', 'PUBLISH'). */
  @Column(name = "action_type", nullable = false)
  private String actionType;

  /** The user who performed the change. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "changed_by_user_id",
      foreignKey = @ForeignKey(name = "fk_config_changelog_user"))
  private User changedBy;

  /** Timestamp when the change occurred. */
  @Column(name = "changed_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime changedAt;

  /** Detailed JSON information about the change. */
  @Column(name = "details_json", columnDefinition = "jsonb")
  private String detailsJson;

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

  public String getActionType() {
    return actionType;
  }

  public void setActionType(String actionType) {
    this.actionType = actionType;
  }

  public User getChangedBy() {
    return changedBy;
  }

  public void setChangedBy(User changedBy) {
    this.changedBy = changedBy;
  }

  public OffsetDateTime getChangedAt() {
    return changedAt;
  }

  public void setChangedAt(OffsetDateTime changedAt) {
    this.changedAt = changedAt;
  }

  public String getDetailsJson() {
    return detailsJson;
  }

  public void setDetailsJson(String detailsJson) {
    this.detailsJson = detailsJson;
  }
}
