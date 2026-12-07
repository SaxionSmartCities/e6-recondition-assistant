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

@Entity
@Immutable
@Table(name = "workflow_evidence_correction")
public class WorkflowEvidenceCorrection {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "original_evidence_id", nullable = false) private WorkflowEvidenceAssociation original;
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "previous_id") private WorkflowEvidenceCorrection previous;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "replacement_evidence_id", nullable = false) private WorkflowEvidenceAssociation replacement;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "actor_id", nullable = false) private User actor;
  @Column(nullable = false) private String reason;
  @Column(name = "recorded_at", nullable = false) private OffsetDateTime recordedAt;

  protected WorkflowEvidenceCorrection() {}

  public WorkflowEvidenceCorrection(WorkflowEvidenceAssociation original, WorkflowEvidenceCorrection previous,
      WorkflowEvidenceAssociation replacement, User actor, String reason, OffsetDateTime recordedAt) {
    this.original = original;
    this.previous = previous;
    this.replacement = replacement;
    this.actor = actor;
    this.reason = reason;
    this.recordedAt = recordedAt;
  }

  public Long getId() { return id; }
  public WorkflowEvidenceAssociation getOriginal() { return original; }
  public WorkflowEvidenceCorrection getPrevious() { return previous; }
  public WorkflowEvidenceAssociation getReplacement() { return replacement; }
  public User getActor() { return actor; }
  public String getReason() { return reason; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}