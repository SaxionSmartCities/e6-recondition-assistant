package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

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
  /** Stored escalation context. */
  @Column(name = "escalation_context", columnDefinition = "text") private String escalationContext;
  /** Active workflow cursor. */
  @Embedded private JobCursor cursor;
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
  public String getEscalationContext() { return escalationContext; }
  public WorkflowCursor getCursor() { return cursor == null ? null : cursor.toCursor(); }
  public JobCursor getJobCursor() { return cursor; }
  public OffsetDateTime getCreatedAt() { return createdAt; }
  public long getVersion() { return version; }
  public long getWorkflowWriteCount() { return workflowWriteCount; }
  public void markWorkflowWrite() { workflowWriteCount = Math.addExact(workflowWriteCount, 1); }
  public void setOperator(User operator) { this.operator = operator; }
  public void setStatus(JobStatus status) { this.status = status; }
  public void setEscalationContext(String escalationContext) { this.escalationContext = escalationContext; }
  public void setCursor(JobCursor cursor) { this.cursor = cursor; }
  public void setCursor(WorkflowCursor cursor) { this.cursor = JobCursor.from(cursor); }
}