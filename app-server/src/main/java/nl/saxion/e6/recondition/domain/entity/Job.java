package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;

/** Persisted job and its current operational state. */
@Entity
@Table(name = "job")
public class Job {
  /** Job identifier. */
  @Id private long id;
  /** Identifier of the organization. */
  @Column(name = "organization_id", nullable = false, updatable = false) private long organizationId;
  /** Identifier of the device. */
  @Column(name = "device_id", nullable = false, updatable = false) private long deviceId;
  /** Identifier of the operator. */
  @Column(name = "operator_id", nullable = false) private long operatorId;
  /** Identifier of the configuration payload. */
  @Column(name = "configuration_payload_id", nullable = false, updatable = false) private long configurationPayloadId;
  /** Current job status. */
  @Column(nullable = false) private String status;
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

  public Job(long id, long organizationId, long deviceId, long operatorId,
      long configurationPayloadId, String status, OffsetDateTime createdAt) {
    this.id = id;
    this.organizationId = organizationId;
    this.deviceId = deviceId;
    this.operatorId = operatorId;
    this.configurationPayloadId = configurationPayloadId;
    this.status = status;
    this.createdAt = createdAt;
  }

  public long getId() { return id; }
  public long getOrganizationId() { return organizationId; }
  public long getDeviceId() { return deviceId; }
  public long getOperatorId() { return operatorId; }
  public long getConfigurationPayloadId() { return configurationPayloadId; }
  public String getStatus() { return status; }
  public String getCursor() { return cursor; }
  public long getActionRevision() { return actionRevision; }
  public String getCurrentAction() { return currentAction; }
  public String getEscalationContext() { return escalationContext; }
  public OffsetDateTime getCreatedAt() { return createdAt; }
  public long getVersion() { return version; }
  public void markWorkflowWrite() { workflowWriteCount = Math.addExact(workflowWriteCount, 1); }
  public void setOperatorId(long operatorId) { this.operatorId = operatorId; }
  public void setStatus(String status) { this.status = status; }
  public void setCursor(String cursor) { this.cursor = cursor; }
  public void setActionRevision(long actionRevision) { this.actionRevision = actionRevision; }
  public void setCurrentAction(String currentAction) { this.currentAction = currentAction; }
  public void setEscalationContext(String escalationContext) { this.escalationContext = escalationContext; }
}