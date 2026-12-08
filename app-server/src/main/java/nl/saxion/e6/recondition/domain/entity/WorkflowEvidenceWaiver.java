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

/** Immutable record of a waiver of a workflow evidence requirement. */
@Entity
@Immutable
@Table(name = "workflow_evidence_waiver")
public class WorkflowEvidenceWaiver {
  /** Database identifier for the waiver. */
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  /** Evidence requirement being waived. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "requirement_id", nullable = false) private WorkflowEvidenceRequirement requirement;
  /** User who recorded the waiver. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "actor_id", nullable = false) private User actor;
  /** Reason recorded for the waiver. */
  @Column(nullable = false) private String reason;
  /** Time at which the waiver was recorded. */
  @Column(name = "recorded_at", nullable = false) private OffsetDateTime recordedAt;
  protected WorkflowEvidenceWaiver() {}
  public WorkflowEvidenceWaiver(WorkflowEvidenceRequirement requirement, User actor,
      String reason, OffsetDateTime recordedAt) {
    this.requirement = requirement;
    this.actor = actor;
    this.reason = reason;
    this.recordedAt = recordedAt;
  }
  public Long getId() { return id; }
  public WorkflowEvidenceRequirement getRequirement() { return requirement; }
  public User getActor() { return actor; }
  public String getReason() { return reason; }
  public OffsetDateTime getRecordedAt() { return recordedAt; }
}