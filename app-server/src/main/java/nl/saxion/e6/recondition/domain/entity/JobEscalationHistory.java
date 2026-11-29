package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "job_escalation_history")
public class JobEscalationHistory {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(name = "job_id", nullable = false) private UUID jobId;
  @Column(name = "event_type", nullable = false) private String eventType;
  @Column(nullable = false, columnDefinition = "text") private String detail;
  @Column(name = "actor_id", nullable = false) private long actorId;
  @Column(name = "recorded_at", nullable = false) private OffsetDateTime recordedAt;

  protected JobEscalationHistory() {}
  public JobEscalationHistory(UUID jobId, String eventType, String detail, long actorId, OffsetDateTime recordedAt) {
    this.jobId = jobId; this.eventType = eventType; this.detail = detail; this.actorId = actorId; this.recordedAt = recordedAt;
  }
  public Long getId() { return id; }
  public UUID getJobId() { return jobId; }
  public String getEventType() { return eventType; }
  public String getDetail() { return detail; }
  public long getActorId() { return actorId; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}