package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.Immutable;

/** Immutable record of a job workflow event. */
@Entity
@Immutable
@Table(name = "job_workflow_event")
public class JobWorkflowEvent {
  /** Generated event identifier. */
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  /** Job associated with this event. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "job_id", nullable = false, updatable = false) private Job job;
  /** Type of the workflow event. */
  @Column(name = "event_type", nullable = false) private String eventType;
  /** Decision recorded for the event, if present. */
  private String decision;
  /** Priority recorded for the event, if present. */
  private String priority;
  /** Occurrence identifier of the event cursor. */
  @Column(name = "cursor_occurrence_id") private String cursorOccurrenceId;
  /** Rule identifier of the event cursor. */
  @Column(name = "cursor_rule_id") private String cursorRuleId;
  /** Issuer identifying the actor. */
  @Column(name = "actor_issuer") private String actorIssuer;
  /** Subject identifying the actor. */
  @Column(name = "actor_subject") private String actorSubject;
  /** Justification recorded for the event. */
  private String justification;
  /** Whether disposition evidence is outstanding. */
  @Column(name = "outstanding_disposition_evidence", nullable = false) private boolean outstandingDispositionEvidence;
  /** Resolved disposition, if present. */
  @Column(name = "resolved_disposition") private String resolvedDisposition;
  /** Database-managed event recording time. */
  @Column(name = "recorded_at", insertable = false, updatable = false) private OffsetDateTime recordedAt;

  protected JobWorkflowEvent() {}

  public JobWorkflowEvent(Job job, String eventType) {
    this.job = job;
    this.eventType = eventType;
  }

  public JobWorkflowEvent(Job job, String eventType, String occurrence, String rule) {
    this(job, eventType);
    this.cursorOccurrenceId = occurrence;
    this.cursorRuleId = rule;
  }

  public void setOutstandingDispositionEvidence(boolean outstanding) { this.outstandingDispositionEvidence = outstanding; }
  public void setResolvedDisposition(String disposition) { this.resolvedDisposition = disposition; }

  public JobWorkflowEvent(Job job, String decision, String priority, String occurrence, String rule,
      String issuer, String subject, String justification) {
    this(job, "REVIEW");
    this.decision = decision;
    this.priority = priority;
    this.cursorOccurrenceId = occurrence;
    this.cursorRuleId = rule;
    this.actorIssuer = issuer;
    this.actorSubject = subject;
    this.justification = justification;
  }

  public Long getId() { return id; }
  public Job getJob() { return job; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}