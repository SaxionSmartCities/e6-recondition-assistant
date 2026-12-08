package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import org.hibernate.annotations.Immutable;

/** Immutable association of a staged photo with the workflow event it documents. */
@Entity
@Immutable
@Table(name = "workflow_evidence_association")
public class WorkflowEvidenceAssociation {
  /** Identifier shared with the staged evidence. */
  @Id @Column(name = "evidence_id") private UUID evidenceId;
  /** Staged evidence associated with the event. */
  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @MapsId @JoinColumn(name = "evidence_id") private StagedWorkflowEvidence evidence;
  /** Job associated with the evidence. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "job_id", nullable = false) private Job job;
  /** Workflow event documented by the evidence. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "event_id", nullable = false) private JobWorkflowEvent event;
  /** Workflow context of the evidence. */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false) private EvidenceContext context;
  /** Associated occurrence identifier, when present. */
  @Column(name = "occurrence_id") private String occurrenceId;
  /** Associated rule identifier, when present. */
  @Column(name = "rule_id") private String ruleId;
  /** Associated disposition, when present. */
  private String disposition;

  protected WorkflowEvidenceAssociation() {}

  public WorkflowEvidenceAssociation(StagedWorkflowEvidence evidence, Job job, JobWorkflowEvent event,
      EvidenceContext context, String occurrenceId, String ruleId, String disposition) {
    this.evidence = evidence;
    this.job = job;
    this.event = event;
    this.context = context;
    this.occurrenceId = occurrenceId;
    this.ruleId = ruleId;
    this.disposition = disposition;
  }

  public StagedWorkflowEvidence getEvidence() { return evidence; }
  public JobWorkflowEvent getEvent() { return event; }
  public EvidenceContext getContext() { return context; }
  public String getOccurrenceId() { return occurrenceId; }
  public String getRuleId() { return ruleId; }
  public String getDisposition() { return disposition; }
}