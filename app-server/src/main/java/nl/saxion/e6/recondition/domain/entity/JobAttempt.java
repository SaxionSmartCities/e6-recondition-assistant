package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "job_attempt")
public class JobAttempt {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(name = "job_step_id", nullable = false) private long jobStepId;
  @Column(name = "action_revision", nullable = false) private long actionRevision;
  @Column(nullable = false, columnDefinition = "text") private String answers;
  @Column(columnDefinition = "text") private String notes;
  @Column(name = "evidence_references", nullable = false, columnDefinition = "text") private String evidenceReferences;
  @Column(nullable = false, columnDefinition = "text") private String outcome;
  @Column(name = "actor_id", nullable = false) private long actorId;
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