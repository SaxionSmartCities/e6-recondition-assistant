package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "job_audit_event")
public class JobAudit {
  @EmbeddedId private JobAuditId id;
  @Column(name = "organization_id", nullable = false) private long organizationId;
  @Column(name = "event_type", nullable = false) private String eventType;
  @Column(nullable = false) private String detail;
  @Column(name = "actor_issuer", nullable = false) private String actorIssuer;
  @Column(name = "actor_subject", nullable = false) private String actorSubject;
  @Column(name = "recorded_at", nullable = false) private OffsetDateTime recordedAt;

  protected JobAudit() {}

  public JobAudit(String jobId, String eventId, long organizationId, String eventType,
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