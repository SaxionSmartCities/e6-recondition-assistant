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
import java.time.OffsetDateTime;

@Entity
@Table(name = "configuration_change_log")
public class ConfigurationChangeLog {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configuration_change_log_id_seq")
  @SequenceGenerator(
      name = "configuration_change_log_id_seq",
      sequenceName = "configuration_change_log_id_seq",
      allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "configuration_version_id", nullable = false)
  private ConfigurationVersion configurationVersion;

  @Column(name = "action_type", nullable = false)
  private String actionType;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "changed_by_user_id")
  private User changedBy;

  @Column(name = "changed_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime changedAt;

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
