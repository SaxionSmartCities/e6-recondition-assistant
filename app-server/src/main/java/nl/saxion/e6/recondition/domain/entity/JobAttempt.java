package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.Immutable;

/** Immutable record of an attempt at a job step. */
@Entity
@Immutable
@Table(name = "job_attempt")
public class JobAttempt {
  /** Generated attempt identifier. */
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  /** Identifier of the job step. */
  @Column(name = "job_step_id", nullable = false) private long jobStepId;
  /** Action revision associated with the attempt. */
  @Column(name = "action_revision", nullable = false) private long actionRevision;
  /** Stored answers. */
  @Column(nullable = false, columnDefinition = "text") private String answers;
  /** Optional notes. */
  @Column(columnDefinition = "text") private String notes;
  /** Stored evidence references. */
  @Column(name = "evidence_references", nullable = false, columnDefinition = "text") private String evidenceReferences;
  /** Stored attempt outcome. */
  @Column(nullable = false, columnDefinition = "text") private String outcome;
  /** Identifier of the actor. */
  @Column(name = "actor_id", nullable = false) private long actorId;
  /** Time the attempt was recorded. */
  @Column(name = "recorded_at", nullable = false) private OffsetDateTime recordedAt;

  protected JobAttempt() {}
  public JobAttempt(long jobStepId, long actionRevision, String answers, String notes,
      String evidenceReferences, String outcome, long actorId, OffsetDateTime recordedAt) {
    this.jobStepId = jobStepId; this.actionRevision = actionRevision; this.answers = answers;
    this.notes = notes; this.evidenceReferences = evidenceReferences; this.outcome = outcome;
    this.actorId = actorId; this.recordedAt = recordedAt;
  }
  public Long getId() { return id; }
  public long getJobStepId() { return jobStepId; }
  public long getActionRevision() { return actionRevision; }
  public String getAnswers() { return answers; }
  public String getNotes() { return notes; }
  public String getEvidenceReferences() { return evidenceReferences; }
  public String getOutcome() { return outcome; }
  public long getActorId() { return actorId; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}