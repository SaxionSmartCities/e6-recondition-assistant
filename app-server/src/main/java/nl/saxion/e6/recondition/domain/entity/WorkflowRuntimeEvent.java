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
@Table(name = "workflow_runtime_event")
public class WorkflowRuntimeEvent {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(name = "job_id", nullable = false) private UUID jobId;
  @Column(name = "event_type", nullable = false) private String eventType;
  @Column(name = "recorded_at", insertable = false, updatable = false) private OffsetDateTime recordedAt;

  protected WorkflowRuntimeEvent() {}

  public WorkflowRuntimeEvent(UUID jobId, String eventType) {
    this.jobId = jobId;
    this.eventType = eventType;
  }

  public Long getId() { return id; }
}