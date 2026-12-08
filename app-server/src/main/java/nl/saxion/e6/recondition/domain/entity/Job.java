package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import nl.saxion.e6.recondition.domain.JobStatus;

/** Persisted job and its current operational state. */
@Entity
@Table(name = "job")
public class Job {
  /** Job identifier. */
  @Id private long id;
  /** Organization owning the job. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "organization_id", nullable = false, updatable = false) private Organization organization;
  /** Device being reconditioned. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "device_id", nullable = false, updatable = false) private Device device;
  /** Assigned operator. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "operator_id", nullable = false) private User operator;
  /** Pinned configuration payload. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "configuration_payload_id", nullable = false, updatable = false) private ConfigurationPayload configurationPayload;
  /** Current job status. */
  @Enumerated(EnumType.STRING) @Column(nullable = false) private JobStatus status;
  /** Stored workflow cursor. */
  @Column(columnDefinition = "text") private String cursor;
  /** Revision of the current action. */
  @Column(name = "action_revision", nullable = false) private long actionRevision;
  /** Stored current action. */
  @Column(name = "current_action", columnDefinition = "text") private String currentAction;
  /** Stored escalation context. */
  @Column(name = "escalation_context", columnDefinition = "text") private String escalationContext;
  /** Time the job was created. */
  @Column(name = "created_at", nullable = false, updatable = false) private OffsetDateTime createdAt;
  /** Optimistic locking version. */
  @Version @Column(name = "record_version", nullable = false) private long version;
  /** Counter incremented when marking a workflow write. */
  @Column(name = "workflow_write_count", nullable = false) private long workflowWriteCount;

  protected Job() {}

  public Job(long id, Organization organization, Device device, User operator,
      ConfigurationPayload configurationPayload, JobStatus status, OffsetDateTime createdAt) {
    this.id = id;
    this.organization = organization;
    this.device = device;
    this.operator = operator;
    this.configurationPayload = configurationPayload;
    this.status = status;
    this.createdAt = createdAt;
  }

  public long getId() { return id; }
  public Organization getOrganization() { return organization; }
  public Device getDevice() { return device; }
  public User getOperator() { return operator; }
  public ConfigurationPayload getConfigurationPayload() { return configurationPayload; }
  public long getOrganizationId() { return organization.getId(); }
  public long getDeviceId() { return device.getId(); }
  public long getOperatorId() { return operator.getId(); }
  public long getConfigurationPayloadId() { return configurationPayload.getId(); }
  public JobStatus getStatus() { return status; }
  public String getCursor() { return cursor; }
  public long getActionRevision() { return actionRevision; }
  public String getCurrentAction() { return currentAction; }
  public String getEscalationContext() { return escalationContext; }
  public OffsetDateTime getCreatedAt() { return createdAt; }
  public long getVersion() { return version; }
  public void markWorkflowWrite() { workflowWriteCount = Math.addExact(workflowWriteCount, 1); }
  public void setOperator(User operator) { this.operator = operator; }
  public void setStatus(JobStatus status) { this.status = status; }
  public void setCursor(String cursor) { this.cursor = cursor; }
  public void setActionRevision(long actionRevision) { this.actionRevision = actionRevision; }
  public void setCurrentAction(String currentAction) { this.currentAction = currentAction; }
  public void setEscalationContext(String escalationContext) { this.escalationContext = escalationContext; }
}