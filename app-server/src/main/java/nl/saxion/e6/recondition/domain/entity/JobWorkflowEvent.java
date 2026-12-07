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
@Table(name = "job_workflow_event")
public class JobWorkflowEvent {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(name = "job_id", nullable = false) private UUID jobId;
  @Column(name = "event_type", nullable = false) private String eventType;
  private String decision;
  private String priority;
  @Column(name = "cursor_occurrence_id") private String cursorOccurrenceId;
  @Column(name = "cursor_rule_id") private String cursorRuleId;
  @Column(name = "actor_issuer") private String actorIssuer;
  @Column(name = "actor_subject") private String actorSubject;
  private String justification;
  @Column(name = "outstanding_disposition_evidence", nullable = false) private boolean outstandingDispositionEvidence;
  @Column(name = "resolved_disposition") private String resolvedDisposition;
  @Column(name = "recorded_at", insertable = false, updatable = false) private OffsetDateTime recordedAt;

  protected JobWorkflowEvent() {}

  public JobWorkflowEvent(UUID jobId, String eventType) {
    this.jobId = jobId;
    this.eventType = eventType;
  }

  public JobWorkflowEvent(UUID jobId, String eventType, String occurrence, String rule) {
    this(jobId, eventType);
    this.cursorOccurrenceId = occurrence;
    this.cursorRuleId = rule;
  }

  public void setOutstandingDispositionEvidence(boolean outstanding) { this.outstandingDispositionEvidence = outstanding; }
  public void setResolvedDisposition(String disposition) { this.resolvedDisposition = disposition; }

  public JobWorkflowEvent(UUID jobId, String decision, String priority, String occurrence, String rule,
      String issuer, String subject, String justification) {
    this(jobId, "REVIEW");
    this.decision = decision;
    this.priority = priority;
    this.cursorOccurrenceId = occurrence;
    this.cursorRuleId = rule;
    this.actorIssuer = issuer;
    this.actorSubject = subject;
    this.justification = justification;
  }

  public Long getId() { return id; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}