package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Audit event associated with a job. */
@Entity
@Table(name = "job_audit_event")
public class JobAudit {
  /** Composite job and event identifier. */
  @EmbeddedId private JobAuditId id;
  /** Identifier of the organization. */
  @Column(name = "organization_id", nullable = false) private long organizationId;
  /** Type of the audit event. */
  @Column(name = "event_type", nullable = false) private String eventType;
  /** Event detail. */
  @Column(nullable = false) private String detail;
  /** Issuer identifying the actor. */
  @Column(name = "actor_issuer", nullable = false) private String actorIssuer;
  /** Subject identifying the actor. */
  @Column(name = "actor_subject", nullable = false) private String actorSubject;
  /** Time the event was recorded. */
  @Column(name = "recorded_at", nullable = false) private OffsetDateTime recordedAt;

  protected JobAudit() {}

  public JobAudit(long jobId, String eventId, long organizationId, String eventType,
      String detail, String actorIssuer, String actorSubject) {
    this.id = new JobAuditId(jobId, eventId);
    this.organizationId = organizationId;
    this.eventType = eventType;
    this.detail = detail;
    this.actorIssuer = actorIssuer;
    this.actorSubject = actorSubject;
  }

  public JobAuditId getId() { return id; }
  public long getOrganizationId() { return organizationId; }
  public String getEventType() { return eventType; }
  public String getDetail() { return detail; }
  public String getActorIssuer() { return actorIssuer; }
  public String getActorSubject() { return actorSubject; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}