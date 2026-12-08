package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.Immutable;

/** Immutable record of a job escalation event. */
@Entity
@Immutable
@Table(name = "job_escalation_history")
public class JobEscalationHistory {
  /** Generated history record identifier. */
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  /** Identifier of the job. */
  @Column(name = "job_id", nullable = false) private long jobId;
  /** Type of the escalation event. */
  @Column(name = "event_type", nullable = false) private String eventType;
  /** Event detail. */
  @Column(nullable = false, columnDefinition = "text") private String detail;
  /** Identifier of the actor. */
  @Column(name = "actor_id", nullable = false) private long actorId;
  /** Time the event was recorded. */
  @Column(name = "recorded_at", nullable = false) private OffsetDateTime recordedAt;

  protected JobEscalationHistory() {}
  public JobEscalationHistory(long jobId, String eventType, String detail, long actorId, OffsetDateTime recordedAt) {
    this.jobId = jobId; this.eventType = eventType; this.detail = detail; this.actorId = actorId; this.recordedAt = recordedAt;
  }
  public Long getId() { return id; }
  public long getJobId() { return jobId; }
  public String getEventType() { return eventType; }
  public String getDetail() { return detail; }
  public long getActorId() { return actorId; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}