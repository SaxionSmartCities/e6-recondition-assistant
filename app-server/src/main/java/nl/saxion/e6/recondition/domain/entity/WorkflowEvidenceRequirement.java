package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "workflow_evidence_requirement")
public class WorkflowEvidenceRequirement {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "job_id", nullable = false) private Job job;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "event_id", nullable = false) private JobWorkflowEvent event;
  @Enumerated(EnumType.STRING) @Column(nullable = false) private EvidenceContext context;
  @Column(name = "occurrence_id") private String occurrenceId;
  @Column(name = "rule_id") private String ruleId;
  private String disposition;

  protected WorkflowEvidenceRequirement() {}
  public WorkflowEvidenceRequirement(Job job, JobWorkflowEvent event, EvidenceContext context,
      String occurrenceId, String ruleId, String disposition) {
    this.job = job;
    this.event = event;
    this.context = context;
    this.occurrenceId = occurrenceId;
    this.ruleId = ruleId;
    this.disposition = disposition;
  }
  public Long getId() { return id; }
  public Job getJob() { return job; }
  public JobWorkflowEvent getEvent() { return event; }
  public EvidenceContext getContext() { return context; }
  public String getOccurrenceId() { return occurrenceId; }
  public String getRuleId() { return ruleId; }
  public String getDisposition() { return disposition; }
}